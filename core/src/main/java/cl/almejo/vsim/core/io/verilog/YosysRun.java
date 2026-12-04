package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.CircuitFormatException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Runs Yosys on Verilog files (spec 2026-12-01 «Importar Verilog» §3.1). Every run copies the sources into a fresh
 * temporary directory and runs Yosys there, with that directory as its working directory and relative file names:
 * YoWASP only sees its working directory and cannot write {@code /dev/stdout}. The JSON is read back from
 * {@link YosysScripts#OUTPUT_FILE} and the directory is deleted whatever happens. The process is stopped when the
 * caller cancels or the timeout passes.
 */
public final class YosysRun {

    /** The first run of a YoWASP installation compiles itself and takes about a minute and a half. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(5);

    private static final String DIRECTORY_PREFIX = "vsim-yosys";
    private static final long POLL_MILLISECONDS = 50;
    private static final long OUTPUT_JOIN_MILLISECONDS = 2000;
    private static final long STOP_WAIT_MILLISECONDS = 1000;
    private static final String OUTPUT_THREAD = "yosys-output";
    /** The first number a repeated file name gets in front of it: {@code 2-name}. */
    private static final int FIRST_REPEAT = 2;
    private static final String QUIET = "-q";
    private static final String SCRIPT = "-p";
    private static final String VERSION = "-V";
    private static final int LAST_LINES_OF_THE_LOG = 3;

    /** What a process did: how it ended and everything it wrote. */
    private record Execution(int exitCode, String log) {
        boolean succeeded() {
            return exitCode == 0;
        }

        /** The output's lines, stripped, without the empty ones. */
        List<String> meaningfulLines() {
            return log.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        }
    }

    /** The files copied into the directory, under the names Yosys is told; {@code originals} undoes a renaming. */
    private record Copies(List<String> names, Map<String, String> originals) {
    }

    private final YosysCommand command;
    private final ProcessLauncher launcher;
    private final Duration timeout;

    public YosysRun(YosysCommand command, ProcessLauncher launcher, Duration timeout) {
        this.command = Objects.requireNonNull(command, "command");
        this.launcher = Objects.requireNonNull(launcher, "launcher");
        this.timeout = Objects.requireNonNull(timeout, "timeout");
    }

    /** The first line of what {@code -V} prints, such as {@code Yosys 0.71 (git sha1 …)}. */
    public String version() throws YosysFailure {
        Path directory = newDirectory();
        try {
            Execution execution = execute(directory, List.of(VERSION), () -> false);
            List<String> lines = execution.meaningfulLines();
            if (!execution.succeeded() || lines.isEmpty()) {
                throw new YosysFailure(describe(execution), List.of(), execution.log());
            }
            return lines.getFirst();
        } finally {
            delete(directory);
        }
    }

    /**
     * The modules {@code sources} define that no other module uses, and Yosys's guess of the top one.
     *
     * @throws YosysFailure {@link YosysFailure.Reason#REJECTED} when Yosys refuses the Verilog
     */
    public ModuleChoice modules(List<Path> sources, BooleanSupplier cancelled) throws YosysFailure {
        Path directory = newDirectory();
        try {
            Copies copies = copy(sources, directory);
            Execution execution = withFallback(copies, cancelled, directory,
                    reader -> YosysScripts.modules(copies.names(), reader));
            if (!execution.succeeded()) {
                throw new YosysFailure(describe(execution), errorsOf(execution, copies), execution.log());
            }
            YosysNetlist all = readOrFail(directory.resolve(YosysScripts.OUTPUT_FILE), execution);
            Path guessFile = directory.resolve(YosysScripts.TOP_FILE);
            Optional<String> guessed = Files.exists(guessFile)
                    ? readOrFail(guessFile, execution).topModule() : Optional.empty();
            return ModuleChoice.of(all, guessed);
        } finally {
            delete(directory);
        }
    }

    /**
     * Module {@code top} of {@code sources} at {@code level}: the netlist, or the errors Yosys gave when it refused
     * the Verilog (then there is no netlist).
     */
    public YosysOutcome circuit(List<Path> sources, VerilogLevel level, String top, BooleanSupplier cancelled)
            throws YosysFailure {
        Path directory = newDirectory();
        try {
            Copies copies = copy(sources, directory);
            Execution execution = withFallback(copies, cancelled, directory,
                    reader -> YosysScripts.circuit(level, copies.names(), top, reader));
            return outcome(directory, execution, copies);
        } finally {
            delete(directory);
        }
    }

    /**
     * Runs the script with slang reading the {@code .sv} files; when slang is what refused the sources (see
     * {@link YosysLog#slangRejected}) runs it again with the classic reader and keeps that run if it succeeded. When
     * both refuse, slang's run is the one returned: its messages are the clearer ones. Timeouts, cancels and a Yosys
     * that does not start are exceptions of the first run and never get here.
     */
    private Execution withFallback(Copies copies, BooleanSupplier cancelled, Path directory,
                                   Function<YosysScripts.Reader, String> script) throws YosysFailure {
        Execution first = execute(directory, List.of(QUIET, SCRIPT, script.apply(YosysScripts.Reader.SLANG)),
                cancelled);
        if (first.succeeded() || !YosysScripts.hasSystemVerilog(copies.names())
                || !YosysLog.slangRejected(first.log())) {
            return first;
        }
        Execution second = execute(directory, List.of(QUIET, SCRIPT, script.apply(YosysScripts.Reader.CLASSIC)),
                cancelled);
        return second.succeeded() ? second : first;
    }

    private YosysOutcome outcome(Path directory, Execution execution, Copies copies) {
        List<YosysMessage> warnings = renamed(YosysLog.warnings(execution.log()), copies);
        Path file = directory.resolve(YosysScripts.OUTPUT_FILE);
        if (execution.succeeded() && Files.exists(file)) {
            try (InputStream input = Files.newInputStream(file)) {
                YosysNetlist netlist = YosysNetlistReader.read(input);
                return new YosysOutcome(Optional.of(netlist), List.of(), warnings, execution.log(),
                        VerilogSources.read(directory, netlist));
            } catch (CircuitFormatException | IOException unreadable) {
                return refused(List.of(YosysMessage.notANetlist()), warnings, execution);
            }
        }
        List<YosysMessage> errors = errorsOf(execution, copies);
        return refused(execution.succeeded() ? List.of(YosysMessage.noOutput())
                : errors, warnings, execution);
    }

    private static YosysOutcome refused(List<YosysMessage> errors, List<YosysMessage> warnings, Execution execution) {
        return new YosysOutcome(Optional.empty(), errors, warnings, execution.log(),
                new VerilogSources.Read(List.of(), List.of()));
    }

    /**
     * The error lines of the log; when there are none, one line that says how the process ended: it said nothing (its
     * exit code), it crashed (the log has a crash's signature) or it printed something else and failed (its exit
     * code; the log keeps what it printed).
     */
    private static List<YosysMessage> errorsOf(Execution execution, Copies copies) {
        List<YosysMessage> errors = renamed(YosysLog.errors(execution.log()), copies);
        if (!errors.isEmpty()) {
            return errors;
        }
        if (execution.meaningfulLines().isEmpty()) {
            return List.of(YosysMessage.exitCode(execution.exitCode()));
        }
        return List.of(YosysLog.crashed(execution.log()) ? YosysMessage.crashed()
                : YosysMessage.failed(execution.exitCode()));
    }

    /** For the log and the exception's message (never shown to the user): Yosys's last lines, or its exit code. */
    private static String describe(Execution execution) {
        return execution.meaningfulLines().isEmpty() ? "Yosys ended with code " + execution.exitCode()
                : lastLines(execution);
    }

    /** Yosys's own last lines: its words, not ours. */
    private static String lastLines(Execution execution) {
        List<String> lines = execution.meaningfulLines();
        return String.join(" ", lines.subList(Math.max(0, lines.size() - LAST_LINES_OF_THE_LOG), lines.size()));
    }

    private static List<YosysMessage> renamed(List<YosysMessage> messages, Copies copies) {
        return messages.stream().map(message -> new YosysMessage(
                message.kind(), message.file().map(name -> copies.originals().getOrDefault(name, name)),
                message.line(), message.text())).toList();
    }

    private static YosysNetlist readOrFail(Path file, Execution execution) throws YosysFailure {
        if (!Files.exists(file)) {
            throw new YosysFailure(file.getFileName() + " was not written", List.of(YosysMessage.noOutput()),
                    execution.log());
        }
        try (InputStream input = Files.newInputStream(file)) {
            return YosysNetlistReader.read(input);
        } catch (CircuitFormatException | IOException unreadable) {
            throw new YosysFailure(YosysFailure.Reason.IO, "cannot read " + file.getFileName(), unreadable);
        }
    }

    private Execution execute(Path directory, List<String> arguments, BooleanSupplier cancelled)
            throws YosysFailure {
        List<String> words = new ArrayList<>(command.words());
        words.addAll(arguments);
        Process process;
        try {
            process = launcher.start(words, directory);
        } catch (IOException notStarted) {
            throw new YosysFailure(YosysFailure.Reason.NOT_FOUND, String.valueOf(notStarted.getMessage()), notStarted);
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader = Thread.ofPlatform().daemon().name(OUTPUT_THREAD).start(() -> drain(process, output));
        try {
            waitFor(process, cancelled);
            reader.join(OUTPUT_JOIN_MILLISECONDS);
            return new Execution(process.exitValue(), output.toString(StandardCharsets.UTF_8));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new YosysFailure(YosysFailure.Reason.CANCELLED, "interrupted", interrupted);
        } finally {
            stop(process);
        }
    }

    /**
     * Kills the process if it still runs and waits a moment for it to go, so it is not writing into the temporary
     * directory while that is deleted.
     */
    private static void stop(Process process) {
        if (!process.isAlive()) {
            return;
        }
        process.destroyForcibly();
        try {
            process.waitFor(STOP_WAIT_MILLISECONDS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static void drain(Process process, ByteArrayOutputStream output) {
        try (InputStream input = process.getInputStream()) {
            input.transferTo(output);
        } catch (IOException closed) {
            // the process was stopped: what it wrote so far is the log
        }
    }

    private void waitFor(Process process, BooleanSupplier cancelled) throws YosysFailure, InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!process.waitFor(POLL_MILLISECONDS, TimeUnit.MILLISECONDS)) {
            if (cancelled.getAsBoolean()) {
                stop(process);
                throw new YosysFailure(YosysFailure.Reason.CANCELLED, "cancelled");
            }
            if (System.nanoTime() - deadline >= 0) {
                stop(process);
                throw new YosysFailure(YosysFailure.Reason.TIMEOUT, "Yosys took more than " + timeout.toSeconds()
                        + " s");
            }
        }
    }

    private static Path newDirectory() throws YosysFailure {
        try {
            return Files.createTempDirectory(DIRECTORY_PREFIX);
        } catch (IOException exception) {
            throw new YosysFailure(YosysFailure.Reason.IO, "cannot make a temporary directory", exception);
        }
    }

    private static Copies copy(List<Path> sources, Path directory) throws YosysFailure {
        List<String> names = new ArrayList<>();
        Map<String, String> originals = new HashMap<>();
        Set<String> taken = new HashSet<>();
        for (Path source : sources) {
            String original = String.valueOf(source.getFileName());
            String name = uniqueName(YosysScripts.safeName(original), taken);
            try {
                Files.copy(source, directory.resolve(name));
            } catch (IOException exception) {
                throw new YosysFailure(YosysFailure.Reason.IO, "cannot copy " + source, exception);
            }
            names.add(name);
            if (!name.equals(original)) {
                originals.put(name, original);
            }
        }
        return new Copies(names, originals);
    }

    /** {@code name}, or {@code 2-name}, {@code 3-name}… when two sources share a file name. */
    private static String uniqueName(String name, Set<String> taken) {
        String candidate = name;
        for (int number = FIRST_REPEAT; !taken.add(candidate); number++) {
            candidate = number + "-" + name;
        }
        return candidate;
    }

    private static void delete(Path directory) {
        try (Stream<Path> tree = Files.walk(directory)) {
            tree.sorted(Comparator.reverseOrder()).forEach(YosysRun::deleteOne);
        } catch (IOException | UncheckedIOException unremovable) {
            directory.toFile().deleteOnExit();
        }
    }

    private static void deleteOne(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
