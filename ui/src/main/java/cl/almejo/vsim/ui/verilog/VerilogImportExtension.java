package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.io.verilog.ModuleChoice;
import cl.almejo.vsim.core.io.verilog.ProcessLauncher;
import cl.almejo.vsim.core.io.verilog.VerilogImporter;
import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.core.io.verilog.VerilogNotes;
import cl.almejo.vsim.core.io.verilog.VerilogSources;
import cl.almejo.vsim.core.io.verilog.YosysCommand;
import cl.almejo.vsim.core.io.verilog.YosysFailure;
import cl.almejo.vsim.core.io.verilog.YosysNetlist;
import cl.almejo.vsim.core.io.verilog.YosysNetlistReader;
import cl.almejo.vsim.core.io.verilog.YosysOutcome;
import cl.almejo.vsim.core.io.verilog.YosysRun;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.DaemonThreads;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.importreport.Delayer;
import cl.almejo.vsim.ui.importreport.ImportDialogs;
import cl.almejo.vsim.ui.importreport.ImportHost;
import cl.almejo.vsim.ui.importreport.ImportJob;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.ImportMenu;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.JMenuItem;
import java.awt.Component;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Archivo ▸ Importar ▸ «Verilog…»: opens the import window ({@link VerilogImportPanel}), and then either runs Yosys
 * on the chosen {@code .v} / {@code .sv} files or reads a JSON the user made with Yosys. Yosys runs off the event
 * thread ({@link ImportJob}): first a quick pass that finds the modules (the user is asked only when more than one could
 * be the main one), then the pass that makes the circuit; a JSON is read the same way. The drawing is made off the
 * event thread too, and opens as a new unsaved document named after the module. Notes (and Yosys's warnings) go to the
 * shared import report; errors in the Verilog are listed with their lines and nothing is imported.
 */
public final class VerilogImportExtension implements EditorExtension {

    private static final ImportHost.Texts TEXTS = new ImportHost.Texts(VerilogImportTexts.REPORT_TITLE,
            VerilogImportTexts.REPORT_SUMMARY, VerilogImportTexts.PROBLEM_TITLE);
    /** The standard parts only: the machines of the netlist become definitions inside the imported document. */
    private static final ComponentTypeRegistry BASE_REGISTRY = StandardComponentTypes.registry();
    /**
     * When the «La primera vez Yosys se prepara» line joins the progress dialog, counted from the dialog's showing
     * (it shows 2 s into the import): about 10 s into it.
     */
    private static final long SLOW_NOTE_DELAY_MILLISECONDS = 8000;
    private static final String PROBE_THREAD = "yosys-probe";
    private static final String IMPORT_THREAD = "verilog-import";

    /** What runs Yosys: how its process starts, where the PATH is looked at, and the thread that checks it. */
    record Environment(ProcessLauncher launcher, Function<String, Optional<Path>> which, Executor checkWorker) {

        /** The real one: system processes, the system PATH and a thread of its own for the check. */
        static Environment system() {
            return new Environment(ProcessLauncher.system(), YosysCommand.systemPath(),
                    DaemonThreads.single(PROBE_THREAD));
        }
    }

    /** What the first job reads: the netlist, the Verilog files its cells name, and the notes Yosys's warnings add. */
    private record Loaded(YosysNetlist netlist, VerilogSources.Read sources,
                          Function<String, List<ImportNote>> warnings) {
    }

    /** What a Yosys job gives: its result, or why Yosys could not give it (a checked failure cannot cross the job). */
    private sealed interface Attempt<T> {

        record Succeeded<T>(T result) implements Attempt<T> {
        }

        record Failed<T>(YosysFailure failure) implements Attempt<T> {
        }

        @FunctionalInterface
        interface Work<T> {
            T run() throws YosysFailure;
        }

        static <T> Attempt<T> of(Work<T> work) {
            try {
                return new Succeeded<>(work.run());
            } catch (YosysFailure failure) {
                return new Failed<>(failure);
            }
        }
    }

    private final Supplier<Path> startDirectory;
    private final Consumer<Path> chosen;
    private final VerilogAsks asks;
    private final Environment environment;
    private final ImportHost host;
    private final YosysProbe probe;

    /** The real thing; the choosers start in {@code startDirectory} and tell {@code chosen} which file they took. */
    public VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen) {
        this(startDirectory, chosen, VerilogAsks.swing(), Environment.system(),
                ImportHost.swing(VerilogImportTexts.PROGRESS_TEXT, IMPORT_THREAD, TEXTS));
    }

    VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen, VerilogAsks asks,
                           Environment environment, Function<Component, Optional<WindowCommands>> windowOf,
                           ImportDialogs dialogs, Executor worker, Executor eventThread, Delayer delayer) {
        this(startDirectory, chosen, asks, environment,
                new ImportHost(windowOf, dialogs, worker, eventThread, delayer, TEXTS));
    }

    private VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen, VerilogAsks asks,
                                   Environment environment, ImportHost host) {
        this.startDirectory = startDirectory;
        this.chosen = chosen;
        this.asks = asks;
        this.environment = environment;
        this.host = host;
        this.probe = new YosysProbe(environment.which(), environment.launcher(), environment.checkWorker(),
                host.eventThread());
    }

    @Override
    public Runnable install(EditorView view) {
        JMenuItem item = new JMenuItem(Messages.text(VerilogImportTexts.MENU_ITEM));
        item.putClientProperty(Actions.SEARCH_TERMS, Messages.text(VerilogImportTexts.SEARCH_TERMS));
        item.addActionListener(event -> openWindow(view));
        Runnable menuRemover = ImportMenu.add(view.menu(MenuId.FILE), item);
        Runnable watchRemover = probe.forgetWhenTheCommandChanges(view.services().preferences());
        return () -> {
            watchRemover.run();
            menuRemover.run();
        };
    }

    private void openWindow(EditorView view) {
        AppPreferences preferences = view.services().preferences();
        asks.window(view, close -> new VerilogImportPanel(preferences, probe, windowActions(preferences),
                request -> begin(request, view), close));
    }

    /** What the window asks of the outside: the choosers (remembering the folder), the command editor, the clipboard. */
    private VerilogImportPanel.Actions windowActions(AppPreferences preferences) {
        return new VerilogImportPanel.Actions() {
            @Override
            public Optional<List<Path>> chooseSources(Component parent) {
                Optional<List<Path>> files = asks.sources(parent, startDirectory.get());
                files.ifPresent(list -> chosen.accept(list.getFirst()));
                return files;
            }

            @Override
            public Optional<Path> chooseJson(Component parent) {
                Optional<Path> file = asks.json(parent, startDirectory.get());
                file.ifPresent(chosen);
                return file;
            }

            @Override
            public void changeYosys(Component parent, Runnable afterwards) {
                YosysCommandPanel panel = new YosysCommandPanel(probe, preferences.yosysCommand().orElse(""),
                        environment.checkWorker(), host.eventThread());
                if (asks.command(parent, panel)) {
                    preferences.setYosysCommand(Optional.of(panel.text()).filter(text -> !text.isEmpty()));
                    probe.forget();
                    afterwards.run();
                }
            }

            @Override
            public void copy(String text) {
                asks.copy(text);
            }
        };
    }

    private void begin(VerilogImportPanel.Request request, EditorView view) {
        switch (request.kind()) {
            case JSON -> readJson(request.files().getFirst(), view);
            case SOURCES -> readSources(request.files(), request.level(), view);
        }
    }

    // --- A Yosys JSON ---

    private void readJson(Path file, EditorView view) {
        ImportJob.Outcome<Loaded> outcome = ImportHost.outcome((read, loaded) -> draw(read, loaded, view),
                (failed, problem) -> tell(failed, problem, view));
        new ImportJob<>(host.worker(), host.eventThread(), host.delayer(), VerilogImportExtension::load,
                host.dialogs().progress(view), outcome).start(file);
    }

    /** On the event thread: picks the module and starts the drawing. */
    private void draw(Path file, Loaded loaded, EditorView view) {
        YosysNetlist netlist = loaded.netlist();
        if (netlist.modules().isEmpty()) {
            host.dialogs().problem(view, Messages.text(VerilogImportTexts.PROBLEM_TITLE),
                    Messages.format(VerilogImportTexts.PROBLEM_NO_MODULES, fileName(file)), "");
            return;
        }
        Optional<String> top = netlist.defaultModule();
        if (top.isEmpty()) {
            top = asks.module(view, VerilogImportTexts.MODULE_QUESTION, List.copyOf(netlist.modules().keySet()),
                    Optional.empty());
        }
        top.ifPresent(module -> drawModule(file, loaded, module, view));
    }

    private void drawModule(Path file, Loaded loaded, String module, EditorView view) {
        ImportJob.Outcome<ImportResult> outcome = ImportHost.outcome(
                (drawn, result) -> host.show(view, result, module, module),
                (failed, problem) -> tell(failed, problem, view));
        // «Cancelar» stops the layout itself, so a big module does not keep the worker busy for the next import.
        ImportJob.CancellableLoader<ImportResult> drawing = (path, cancelled) -> withNotes(
                importModule(loaded, module, cancelled), loaded, module);
        new ImportJob<>(host.worker(), host.eventThread(), host.delayer(), drawing, host.dialogs().progress(view),
                outcome).start(file);
    }

    /** Runs on the worker: the module as a circuit, stopped with a {@code CancellationException} if cancelled. */
    private static ImportResult importModule(Loaded loaded, String module, BooleanSupplier cancelled) {
        return VerilogImporter.importModule(loaded.netlist(), module, BASE_REGISTRY, loaded.sources().texts(),
                type -> Messages.format(VerilogNotes.UNTRANSLATED_TEXT, type), cancelled);
    }

    /** The result with a note for each Verilog file the import could not read, and Yosys's warnings. */
    private static ImportResult withNotes(ImportResult result, Loaded loaded, String module) {
        return loaded.sources().addedTo(result, loaded.netlist().modules().get(module))
                .withNotes(loaded.warnings().apply(module));
    }

    private void tell(Path file, Exception problem, EditorView view) {
        String name = fileName(file);
        String message;
        if (problem instanceof CircuitFormatException format
                && format.reason() == CircuitFormatException.Reason.INVALID_JSON) {
            message = Messages.format(VerilogImportTexts.PROBLEM_NOT_YOSYS, name);
        } else if (problem instanceof CircuitFormatException format
                && format.reason() == CircuitFormatException.Reason.READ_ERROR) {
            message = Messages.format(VerilogImportTexts.PROBLEM_UNREADABLE, name);
        } else {
            message = Messages.format(VerilogImportTexts.PROBLEM_UNEXPECTED, name);
        }
        host.tell(view, file, problem, message);
    }

    /** Runs on the worker: reads the netlist and the sources next to it. */
    private static Loaded load(Path file) throws CircuitFormatException {
        return ImportHost.readFile(file, input -> read(file, input));
    }

    private static Loaded read(Path file, InputStream input) throws CircuitFormatException {
        YosysNetlist netlist = YosysNetlistReader.read(input);
        Path directory = file.toAbsolutePath().getParent();
        return new Loaded(netlist, directory == null ? new VerilogSources.Read(List.of(), List.of())
                : VerilogSources.read(directory, netlist), module -> List.of());
    }

    private static String fileName(Path file) {
        return String.valueOf(file.getFileName());
    }

    // --- Verilog files, through Yosys ---

    private void readSources(List<Path> files, VerilogLevel level, EditorView view) {
        Optional<YosysCommand> command = probe.commandFor(view.services().preferences());
        if (command.isEmpty()) {
            host.dialogs().problem(view, Messages.text(VerilogImportTexts.PROBLEM_TITLE),
                    Messages.text(VerilogImportTexts.FAILURE_NOT_FOUND), "");
            return;
        }
        YosysRun run = probe.runOf(command.get());
        runYosys(files, view, cancelled -> run.modules(files, cancelled),
                attempt -> modulesFound(attempt, run, files, level, view));
    }

    /** Runs {@code work} off the event thread under the Yosys progress dialog; {@code then} gets its attempt. */
    private <T> void runYosys(List<Path> files, EditorView view, YosysWork<T> work,
                              Consumer<Attempt<T>> then) {
        ImportJob.CancellableLoader<Attempt<T>> loader = (first, cancelled) -> Attempt.of(
                () -> work.run(cancelled));
        ImportJob.Outcome<Attempt<T>> outcome = ImportHost.outcome((first, attempt) -> then.accept(attempt),
                (first, problem) -> tell(first, problem, view));
        new ImportJob<>(host.worker(), host.eventThread(), host.delayer(), loader, yosysProgress(files, view),
                outcome).start(files.getFirst());
    }

    /** A Yosys run that stops when {@code cancelled} says so. */
    @FunctionalInterface
    private interface YosysWork<T> {
        T run(BooleanSupplier cancelled) throws YosysFailure;
    }

    /** On the event thread: tells the failure, or goes on to the choice of the module. */
    private void modulesFound(Attempt<ModuleChoice> attempt, YosysRun run, List<Path> files, VerilogLevel level,
                              EditorView view) {
        switch (attempt) {
            case Attempt.Failed<ModuleChoice> failed -> tellFailure(failed.failure(), files.getFirst(), view);
            case Attempt.Succeeded<ModuleChoice> succeeded ->
                    chooseModule(succeeded.result(), run, files, level, view);
        }
    }

    /** Asks which module when more than one could be the main one, and starts the second pass. */
    private void chooseModule(ModuleChoice choice, YosysRun run, List<Path> files, VerilogLevel level,
                              EditorView view) {
        if (choice.modules().isEmpty()) {
            host.dialogs().problem(view, Messages.text(VerilogImportTexts.PROBLEM_TITLE),
                    Messages.text(VerilogImportTexts.FAILURE_NO_MODULES), "");
            return;
        }
        Optional<String> top = choice.needsQuestion()
                ? asks.module(view, VerilogImportTexts.MODULE_QUESTION_SOURCES, choice.modules(), choice.top())
                : Optional.of(choice.modules().getFirst());
        top.ifPresent(module -> readCircuit(run, files, level, module, view));
    }

    private void readCircuit(YosysRun run, List<Path> files, VerilogLevel level, String module, EditorView view) {
        runYosys(files, view, cancelled -> run.circuit(files, level, module, cancelled),
                attempt -> circuitRead(attempt, files.getFirst(), module, view));
    }

    private void circuitRead(Attempt<YosysOutcome> attempt, Path first, String module, EditorView view) {
        switch (attempt) {
            case Attempt.Failed<YosysOutcome> failed -> tellFailure(failed.failure(), first, view);
            case Attempt.Succeeded<YosysOutcome> succeeded -> drawOutcome(succeeded.result(), first, module, view);
        }
    }

    private void drawOutcome(YosysOutcome outcome, Path first, String module, EditorView view) {
        if (outcome.netlist().isEmpty()) {
            asks.errors(view, outcome.errors(), outcome.log());
            return;
        }
        drawModule(first, new Loaded(outcome.netlist().get(), outcome.sources(), outcome::warningNotes), module,
                view);
    }

    private void tellFailure(YosysFailure failure, Path first, EditorView view) {
        switch (failure.reason()) {
            case REJECTED -> asks.errors(view, failure.errors(), failure.log());
            case CANCELLED -> { } // the user cancelled: nothing to say
            case NOT_FOUND -> host.tell(view, first, failure, Messages.text(VerilogImportTexts.FAILURE_NOT_FOUND));
            case TIMEOUT -> host.tell(view, first, failure, Messages.text(VerilogImportTexts.FAILURE_TIMEOUT));
            case IO -> host.tell(view, first, failure, Messages.text(VerilogImportTexts.FAILURE_IO));
        }
    }

    /** The progress dialog of a Yosys run: which files it reads, and the «first time» line when it is slow. */
    private ImportJob.Progress yosysProgress(List<Path> files, EditorView view) {
        String names = String.join(", ", files.stream().map(VerilogImportExtension::fileName).toList());
        ImportJob.Progress dialog = host.dialogs().progress(view,
                Messages.format(VerilogImportTexts.PROGRESS_RUN, names));
        return new SlowNoteProgress(dialog, host.delayer(), SLOW_NOTE_DELAY_MILLISECONDS,
                Messages.text(VerilogImportTexts.PROGRESS_SLOW));
    }
}
