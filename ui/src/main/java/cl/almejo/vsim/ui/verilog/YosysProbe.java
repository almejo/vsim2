package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.ProcessLauncher;
import cl.almejo.vsim.core.io.verilog.YosysCommand;
import cl.almejo.vsim.core.io.verilog.YosysFailure;
import cl.almejo.vsim.core.io.verilog.YosysRun;
import cl.almejo.vsim.core.io.verilog.YosysVersion;
import cl.almejo.vsim.ui.app.AppPreferences;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds out whether Yosys is there and which version it is, off the event thread (the first run of a YoWASP
 * installation takes about a minute and a half), and remembers the answer for the session so the window opens at once
 * the next time. Everything but the check itself runs on the event thread, so the state needs no locks.
 */
final class YosysProbe {

    /** What the window knows about Yosys. */
    sealed interface Status {
        /** The check is running. */
        record Searching() implements Status {
        }

        /** Yosys answered {@code -V}. */
        record Ready(YosysCommand command, String version) implements Status {

            /** The program and its version for the window: {@code yowasp-yosys 0.71}. */
            String display() {
                Path program = Path.of(command.words().getFirst()).getFileName();
                Matcher number = VERSION_NUMBER.matcher(version);
                return program + (number.find() ? " " + number.group(1) : "");
            }
        }

        /** Yosys answered {@code -V} with a release older than {@link YosysVersion#MINIMUM}. */
        record TooOld(YosysCommand command, String version, YosysVersion found) implements Status {
        }

        /** No command, or one that did not run; {@code reason} says how it failed when a command was tried. */
        record Missing(Optional<YosysFailure.Reason> reason) implements Status {
        }
    }

    private static final Pattern VERSION_NUMBER = Pattern.compile("^Yosys\\s+(\\S+)");

    private final Function<String, Optional<Path>> which;
    private final ProcessLauncher launcher;
    private final Executor worker;
    private final Executor eventThread;
    private final Map<String, Status> known = new HashMap<>();
    private final Map<String, List<Consumer<Status>>> waiting = new HashMap<>();

    YosysProbe(Function<String, Optional<Path>> which, ProcessLauncher launcher, Executor worker,
               Executor eventThread) {
        this.which = which;
        this.launcher = launcher;
        this.worker = worker;
        this.eventThread = eventThread;
    }

    /**
     * The command to run: the preference's, or the Yosys of the PATH the last check found ready (an old {@code yosys}
     * gives way to {@code yowasp-yosys}), or else the first one the PATH has; empty when there is none.
     */
    Optional<YosysCommand> commandFor(AppPreferences preferences) {
        if (known.get(preferences.yosysCommand().orElse("")) instanceof Status.Ready ready) {
            return Optional.of(ready.command());
        }
        return commandOf(preferences.yosysCommand());
    }

    /** The command {@code configured} says (blank: the PATH's), without running it. */
    Optional<YosysCommand> commandOf(Optional<String> configured) {
        return configured.map(YosysCommand::parse).filter(command -> !command.words().isEmpty())
                .or(() -> YosysCommand.findOnPath(which));
    }

    /** A run of {@code command} with the timeout of an import. */
    YosysRun runOf(YosysCommand command) {
        return new YosysRun(command, launcher, YosysRun.DEFAULT_TIMEOUT);
    }

    /**
     * Asks for the status and tells {@code listener}, on the event thread, what the status is now
     * ({@link Status.Searching} when it is not known yet) and again when the check ends. A command checked before
     * answers at once, with no second call.
     */
    void requestStatus(AppPreferences preferences, Consumer<Status> listener) {
        String key = preferences.yosysCommand().orElse("");
        Status cached = known.get(key);
        if (cached != null) {
            listener.accept(cached);
            return;
        }
        listener.accept(new Status.Searching());
        List<Consumer<Status>> others = waiting.get(key);
        if (others != null) {
            others.add(listener);
            return;
        }
        List<Consumer<Status>> listeners = new ArrayList<>(List.of(listener));
        waiting.put(key, listeners);
        Optional<String> configured = preferences.yosysCommand();
        worker.execute(() -> probeOnTheWorker(key, configured, listeners));
    }

    /** Runs on the worker; the answer goes back to the event thread. */
    private void probeOnTheWorker(String key, Optional<String> configured, List<Consumer<Status>> listeners) {
        Status found = checkConfiguredOrPath(configured);
        eventThread.execute(() -> answered(key, found, listeners));
    }

    private void answered(String key, Status found, List<Consumer<Status>> listeners) {
        known.put(key, found);
        waiting.remove(key);
        listeners.forEach(each -> each.accept(found));
    }

    /** Forgets what is known, so the next check asks Yosys again (the command or the installation changed). */
    void forget() {
        known.clear();
    }

    /**
     * Forgets what is known whenever the Yosys command in {@code preferences} changes (Preferencias ▸ Verilog edits
     * it with the import window closed or open); other preferences leave it alone. Returns what stops watching.
     */
    Runnable forgetWhenTheCommandChanges(AppPreferences preferences) {
        CommandWatch watch = new CommandWatch(preferences);
        preferences.addListener(watch);
        return () -> preferences.removeListener(watch);
    }

    /** Tells the probe to forget when the command it saw last is not the preference's any more. */
    private final class CommandWatch implements Runnable {
        private final AppPreferences preferences;
        private Optional<String> lastSeenCommand;

        CommandWatch(AppPreferences preferences) {
            this.preferences = preferences;
            this.lastSeenCommand = preferences.yosysCommand();
        }

        @Override
        public void run() {
            Optional<String> currentCommand = preferences.yosysCommand();
            if (!currentCommand.equals(lastSeenCommand)) {
                lastSeenCommand = currentCommand;
                forget();
            }
        }
    }

    /**
     * Runs on the worker: checks the typed or configured command, or, with none, each Yosys of the PATH in order until
     * one is ready (so an old {@code yosys} of the system gives way to {@code yowasp-yosys}). When none is ready, the
     * answer is the first one's (too old, or why it did not run), or missing when the PATH has none.
     */
    Status checkConfiguredOrPath(Optional<String> configured) {
        Optional<YosysCommand> typed = configured.map(YosysCommand::parse)
                .filter(command -> !command.words().isEmpty());
        if (typed.isPresent()) {
            return check(typed);
        }
        Optional<Status> first = Optional.empty();
        for (YosysCommand candidate : YosysCommand.allOnPath(which)) {
            Status status = check(Optional.of(candidate));
            if (status instanceof Status.Ready) {
                return status;
            }
            first = first.or(() -> Optional.of(status));
        }
        return first.orElseGet(() -> new Status.Missing(Optional.empty()));
    }

    /** Runs on the worker: asks {@code command} for its version, or says there is no command. */
    Status check(Optional<YosysCommand> command) {
        if (command.isEmpty()) {
            return new Status.Missing(Optional.empty());
        }
        try {
            String version = runOf(command.get()).version();
            Optional<YosysVersion> found = YosysVersion.parse(version);
            // a line with no number (a custom build) is not turned away: only a release known to be old is
            return found.filter(release -> release.isOlderThan(YosysVersion.MINIMUM))
                    .<Status>map(release -> new Status.TooOld(command.get(), version, release))
                    .orElseGet(() -> new Status.Ready(command.get(), version));
        } catch (YosysFailure failure) {
            return new Status.Missing(Optional.of(failure.reason()));
        }
    }
}
