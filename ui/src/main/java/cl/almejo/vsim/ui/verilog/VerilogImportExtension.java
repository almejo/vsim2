package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.io.verilog.VerilogImporter;
import cl.almejo.vsim.core.io.verilog.VerilogNotes;
import cl.almejo.vsim.core.io.verilog.VerilogSources;
import cl.almejo.vsim.core.io.verilog.YosysNetlist;
import cl.almejo.vsim.core.io.verilog.YosysNetlistReader;
import cl.almejo.vsim.ui.about.ClipboardTarget;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.FileDialogs;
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
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.filechooser.FileNameExtensionFilter;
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
 * Archivo ▸ Importar ▸ «JSON de Yosys…»: VSim does not run Yosys, the user makes the JSON outside (the chooser shows
 * the commands that do it). The file is read off the event thread ({@link ImportJob}); the module to draw is the one
 * Yosys marked as top, the only one, or the one the user picks; the drawing is made off the event thread too, and
 * opens as a new unsaved document named after the module. Notes go to the shared import report.
 */
public final class VerilogImportExtension implements EditorExtension {

    private static final ImportHost.Texts TEXTS = new ImportHost.Texts(VerilogImportTexts.REPORT_TITLE,
            VerilogImportTexts.REPORT_SUMMARY, VerilogImportTexts.PROBLEM_TITLE);
    /** The standard parts only: the machines of the netlist become definitions inside the imported document. */
    private static final ComponentTypeRegistry BASE_REGISTRY = StandardComponentTypes.registry();

    /** Asks the user for the JSON file; empty when cancelled. */
    @FunctionalInterface
    interface Chooser {
        Optional<Path> choose(Component parent, Path directory);
    }

    /** Asks which module to import; empty when cancelled. */
    @FunctionalInterface
    interface ModulePicker {
        Optional<String> pick(Component parent, List<String> modules);
    }

    /** What the first job reads: the netlist and the Verilog files its cells name (the ones found, and the ones not). */
    private record Loaded(YosysNetlist netlist, VerilogSources.Read sources) {
    }

    private final Supplier<Path> startDirectory;
    private final Consumer<Path> chosen;
    private final Chooser chooser;
    private final ModulePicker picker;
    private final ImportHost host;

    /** The real thing; the chooser starts in {@code startDirectory} and tells {@code chosen} which file it took. */
    public VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen) {
        this(startDirectory, chosen, VerilogImportExtension::chooseFile, VerilogImportExtension::pickModule,
                ImportHost.swing(VerilogImportTexts.PROGRESS_TEXT, "verilog-import", TEXTS));
    }

    VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen, Chooser chooser,
                           Function<Component, Optional<WindowCommands>> windowOf, ModulePicker picker,
                           ImportDialogs dialogs, Executor worker, Executor eventThread, Delayer delayer) {
        this(startDirectory, chosen, chooser, picker,
                new ImportHost(windowOf, dialogs, worker, eventThread, delayer, TEXTS));
    }

    private VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen, Chooser chooser,
                                   ModulePicker picker, ImportHost host) {
        this.startDirectory = startDirectory;
        this.chosen = chosen;
        this.chooser = chooser;
        this.picker = picker;
        this.host = host;
    }

    @Override
    public Runnable install(EditorView view) {
        JMenuItem item = new JMenuItem(Messages.text(VerilogImportTexts.MENU_ITEM));
        item.putClientProperty(Actions.SEARCH_TERMS, Messages.text(VerilogImportTexts.SEARCH_TERMS));
        item.addActionListener(event -> chooser.choose(view, startDirectory.get()).ifPresent(file -> {
            chosen.accept(file);
            read(file, view);
        }));
        return ImportMenu.add(view.menu(MenuId.FILE), item);
    }

    private void read(Path file, EditorView view) {
        ImportJob.Outcome<Loaded> outcome = ImportHost.outcome((read, loaded) -> draw(read, loaded, view),
                (failed, problem) -> tell(failed, problem, view));
        new ImportJob<>(host.worker(), host.eventThread(), host.delayer(), VerilogImportExtension::load,
                host.dialogs().progress(view), outcome).start(file);
    }

    /** On the event thread: picks the module and starts the second job, the drawing. */
    private void draw(Path file, Loaded loaded, EditorView view) {
        YosysNetlist netlist = loaded.netlist();
        if (netlist.modules().isEmpty()) {
            host.dialogs().problem(view, Messages.text(VerilogImportTexts.PROBLEM_TITLE),
                    Messages.format(VerilogImportTexts.PROBLEM_NO_MODULES, fileName(file)), "");
            return;
        }
        Optional<String> top = netlist.defaultModule();
        if (top.isEmpty()) {
            top = picker.pick(view, List.copyOf(netlist.modules().keySet()));
        }
        top.ifPresent(module -> drawModule(file, loaded, module, view));
    }

    private void drawModule(Path file, Loaded loaded, String module, EditorView view) {
        ImportJob.Outcome<ImportResult> outcome = ImportHost.outcome(
                (drawn, result) -> host.show(view, result, module, module),
                (failed, problem) -> tell(failed, problem, view));
        // «Cancelar» stops the layout itself, so a big module does not keep the worker busy for the next import.
        ImportJob.CancellableLoader<ImportResult> drawing = (path, cancelled) -> withUnreadSources(
                importModule(loaded, module, cancelled), loaded, module);
        new ImportJob<>(host.worker(), host.eventThread(), host.delayer(), drawing, host.dialogs().progress(view),
                outcome).start(file);
    }

    /** Runs on the worker: the module as a circuit, stopped with a {@code CancellationException} if cancelled. */
    private static ImportResult importModule(Loaded loaded, String module, BooleanSupplier cancelled) {
        return VerilogImporter.importModule(loaded.netlist(), module, BASE_REGISTRY, loaded.sources().texts(),
                type -> Messages.format(VerilogNotes.UNTRANSLATED_TEXT, type), cancelled);
    }

    /** The result with a note for each Verilog file the netlist names and the import could not read. */
    private static ImportResult withUnreadSources(ImportResult result, Loaded loaded, String module) {
        return loaded.sources().addedTo(result, loaded.netlist().modules().get(module));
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
                : VerilogSources.read(directory, netlist));
    }

    private static String fileName(Path file) {
        return String.valueOf(file.getFileName());
    }

    private static Optional<Path> chooseFile(Component parent, Path directory) {
        VerilogHelpPanel help = new VerilogHelpPanel(ClipboardTarget.system()::copy);
        return FileDialogs.chooseOpen(parent, directory, Messages.text(VerilogImportTexts.CHOOSE_TITLE),
                new FileNameExtensionFilter(Messages.text(VerilogImportTexts.CHOOSE_FILTER), "json"),
                new JScrollPane(help));
    }

    private static Optional<String> pickModule(Component parent, List<String> modules) {
        Object picked = JOptionPane.showInputDialog(parent, Messages.text(VerilogImportTexts.MODULE_QUESTION),
                Messages.text(VerilogImportTexts.MODULE_TITLE), JOptionPane.QUESTION_MESSAGE, null,
                modules.toArray(), modules.get(0));
        return Optional.ofNullable(picked).map(String::valueOf);
    }
}
