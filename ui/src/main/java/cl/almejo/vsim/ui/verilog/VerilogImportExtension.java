package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.io.verilog.VerilogImporter;
import cl.almejo.vsim.core.io.verilog.VerilogNotes;
import cl.almejo.vsim.core.io.verilog.YosysNetlist;
import cl.almejo.vsim.core.io.verilog.YosysNetlistReader;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.DaemonThreads;
import cl.almejo.vsim.ui.app.FileDialogs;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.importreport.Delayer;
import cl.almejo.vsim.ui.importreport.EditorReportHost;
import cl.almejo.vsim.ui.importreport.ImportDialogs;
import cl.almejo.vsim.ui.importreport.ImportJob;
import cl.almejo.vsim.ui.importreport.ImportReport;
import cl.almejo.vsim.ui.importreport.ReportHost;
import cl.almejo.vsim.ui.importreport.SwingImportDialogs;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.ImportMenu;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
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

    private static final Logger LOGGER = LoggerFactory.getLogger(VerilogImportExtension.class);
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

    /** What the first job reads: the netlist and the texts of the Verilog files its cells name, when found. */
    private record Loaded(YosysNetlist netlist, List<String> sourceTexts) {
    }

    private final Supplier<Path> startDirectory;
    private final Consumer<Path> chosen;
    private final Chooser chooser;
    private final Function<Component, Optional<WindowCommands>> windowOf;
    private final ModulePicker picker;
    private final ImportDialogs dialogs;
    private final Executor worker;
    private final Executor eventThread;
    private final Delayer delayer;

    /** The real thing; the chooser starts in {@code startDirectory} and tells {@code chosen} which file it took. */
    public VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen) {
        this(startDirectory, chosen, VerilogImportExtension::chooseFile, VerilogImportExtension::windowCommandsOf,
                VerilogImportExtension::pickModule, new SwingImportDialogs(VerilogImportTexts.PROGRESS_TEXT),
                DaemonThreads.single("verilog-import"), SwingUtilities::invokeLater, Delayer.swing());
    }

    VerilogImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen, Chooser chooser,
                           Function<Component, Optional<WindowCommands>> windowOf, ModulePicker picker,
                           ImportDialogs dialogs, Executor worker, Executor eventThread, Delayer delayer) {
        this.startDirectory = startDirectory;
        this.chosen = chosen;
        this.chooser = chooser;
        this.windowOf = windowOf;
        this.picker = picker;
        this.dialogs = dialogs;
        this.worker = worker;
        this.eventThread = eventThread;
        this.delayer = delayer;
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
        ImportJob.Outcome<Loaded> outcome = new ImportJob.Outcome<>() {
            @Override
            public void imported(Path read, Loaded loaded) {
                draw(read, loaded, view);
            }

            @Override
            public void failed(Path failed, Exception problem) {
                tell(failed, problem, view);
            }
        };
        new ImportJob<>(worker, eventThread, delayer, VerilogImportExtension::load, dialogs.progress(view), outcome)
                .start(file);
    }

    /** On the event thread: picks the module and starts the second job, the drawing. */
    private void draw(Path file, Loaded loaded, EditorView view) {
        YosysNetlist netlist = loaded.netlist();
        List<String> modules = List.copyOf(netlist.modules().keySet());
        if (modules.isEmpty()) {
            dialogs.problem(view, Messages.text(VerilogImportTexts.PROBLEM_TITLE),
                    Messages.format(VerilogImportTexts.PROBLEM_NO_MODULES, fileName(file)), "");
            return;
        }
        Optional<String> top = netlist.topModule();
        if (top.isEmpty() && modules.size() == 1) {
            top = Optional.of(modules.get(0));
        }
        if (top.isEmpty()) {
            top = picker.pick(view, modules);
        }
        top.ifPresent(module -> drawModule(file, loaded, module, view));
    }

    private void drawModule(Path file, Loaded loaded, String module, EditorView view) {
        ImportJob.Outcome<ImportResult> outcome = new ImportJob.Outcome<>() {
            @Override
            public void imported(Path drawn, ImportResult result) {
                open(module, result, view);
            }

            @Override
            public void failed(Path failed, Exception problem) {
                tell(failed, problem, view);
            }
        };
        ImportJob.Loader<ImportResult> drawing = path -> VerilogImporter.importModule(loaded.netlist(), module,
                BASE_REGISTRY, loaded.sourceTexts(), type -> Messages.format(VerilogNotes.UNTRANSLATED_TEXT, type));
        new ImportJob<>(worker, eventThread, delayer, drawing, dialogs.progress(view), outcome).start(file);
    }

    private void open(String module, ImportResult result, EditorView view) {
        Optional<EditorView> shown = windowOf.apply(view)
                .flatMap(window -> window.showUntitled(result.document(), module));
        // The report names and goes to the parts of the window that shows the new document.
        ReportHost host = new EditorReportHost(shown, shown.orElse(view).services().preferences());
        ImportReport report = ImportReport.of(result.notes(), host, module);
        if (!report.isEmpty()) {
            // The requester window may be gone (a pristine one is replaced by the new document): its own parent.
            dialogs.report(shown.orElse(null), Messages.text(VerilogImportTexts.REPORT_TITLE),
                    Messages.format(VerilogImportTexts.REPORT_SUMMARY, module, report.noteCount()), report, host);
        }
    }

    private void tell(Path file, Exception problem, EditorView view) {
        LOGGER.warn("Could not import {}", file, problem);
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
        String details = problem.getMessage() + (problem.getCause() == null ? "" : "\n" + problem.getCause());
        dialogs.problem(view, Messages.text(VerilogImportTexts.PROBLEM_TITLE), message, details);
    }

    /** Runs on the worker: reads the netlist and the sources next to it. */
    private static Loaded load(Path file) throws CircuitFormatException {
        try (InputStream input = Files.newInputStream(file)) {
            YosysNetlist netlist = YosysNetlistReader.read(input);
            Path directory = file.toAbsolutePath().getParent();
            return new Loaded(netlist, directory == null ? List.of() : VerilogSources.read(directory, netlist));
        } catch (IOException exception) {
            throw new CircuitFormatException(CircuitFormatException.Reason.READ_ERROR, exception.toString(),
                    exception);
        }
    }

    private static String fileName(Path file) {
        return String.valueOf(file.getFileName());
    }

    private static Optional<Path> chooseFile(Component parent, Path directory) {
        VerilogHelpPanel help = new VerilogHelpPanel(
                text -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null));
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

    private static Optional<WindowCommands> windowCommandsOf(Component component) {
        return SwingUtilities.getWindowAncestor(component) instanceof WindowCommands commands
                ? Optional.of(commands) : Optional.empty();
    }
}
