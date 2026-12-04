package cl.almejo.vsim.ui.logisim;

import cl.almejo.vsim.ui.importreport.Delayer;
import cl.almejo.vsim.ui.importreport.ImportDialogs;
import cl.almejo.vsim.ui.importreport.ImportHost;
import cl.almejo.vsim.ui.importreport.ImportJob;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.core.io.logisim.LogisimImporter;
import cl.almejo.vsim.ui.app.FileDialogs;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.ImportMenu;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.JMenuItem;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Component;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Archivo ▸ Importar ▸ «Circuito de Logisim (.circ) (beta)…»: asks for a file, reads and converts it off the event thread
 * ({@link ImportJob}, with a progress dialog only when it is slow) and opens the result as a new unsaved
 * document named after the file. When the import left notes, the report lists them after the document opens; a file
 * that is not a Logisim project gets a dialog with its own reason.
 */
public final class LogisimImportExtension implements EditorExtension {

    private static final ImportHost.Texts TEXTS = new ImportHost.Texts(LogisimImportTexts.REPORT_TITLE,
            LogisimImportTexts.REPORT_SUMMARY, LogisimImportTexts.PROBLEM_TITLE);
    /** The standard parts only: the file's subcircuits become definitions inside the imported document. */
    private static final ComponentTypeRegistry BASE_REGISTRY = StandardComponentTypes.registry();

    /** Asks the user for the file; empty when cancelled. */
    @FunctionalInterface
    interface Chooser {
        Optional<Path> choose(Component parent, Path directory);
    }

    private final Supplier<Path> startDirectory;
    private final Consumer<Path> chosen;
    private final Chooser chooser;
    private final ImportHost host;

    /** The real thing; the chooser starts in {@code startDirectory} and tells {@code chosen} which file it took. */
    public LogisimImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen) {
        this(startDirectory, chosen, LogisimImportExtension::chooseFile,
                ImportHost.swing(LogisimImportTexts.PROGRESS_TEXT, "logisim-import", TEXTS));
    }

    LogisimImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen, Chooser chooser,
                           Function<Component, Optional<WindowCommands>> windowOf, ImportDialogs dialogs,
                           Executor worker, Executor eventThread, Delayer delayer) {
        this(startDirectory, chosen, chooser, new ImportHost(windowOf, dialogs, worker, eventThread, delayer, TEXTS));
    }

    private LogisimImportExtension(Supplier<Path> startDirectory, Consumer<Path> chosen, Chooser chooser,
                                   ImportHost host) {
        this.startDirectory = startDirectory;
        this.chosen = chosen;
        this.chooser = chooser;
        this.host = host;
    }

    @Override
    public Runnable install(EditorView view) {
        JMenuItem item = new JMenuItem(Messages.text(LogisimImportTexts.MENU_ITEM));
        item.addActionListener(event -> chooser.choose(view, startDirectory.get()).ifPresent(file -> {
            chosen.accept(file);
            importFile(file, view);
        }));
        return ImportMenu.add(view.menu(MenuId.FILE), item);
    }

    private void importFile(Path file, EditorView view) {
        ImportJob.Outcome<ImportResult> outcome = ImportHost.outcome((imported, result) -> open(imported, result, view),
                (failed, problem) -> tell(failed, problem, view));
        new ImportJob<>(host.worker(), host.eventThread(), host.delayer(), LogisimImportExtension::load,
                host.dialogs().progress(view), outcome).start(file);
    }

    private void open(Path file, ImportResult result, EditorView view) {
        // The circuit keeps Logisim's main circuit name (the notes name it so too); the window shows the file's name.
        host.show(view, result, documentName(file), result.document().name());
    }

    private void tell(Path file, Exception problem, EditorView view) {
        String name = String.valueOf(file.getFileName());
        String message;
        if (problem instanceof CircuitFormatException format) {
            message = switch (format.reason()) {
                case READ_ERROR -> Messages.format(LogisimImportTexts.PROBLEM_UNREADABLE, name);
                case NOT_XML -> Messages.format(LogisimImportTexts.PROBLEM_NOT_XML, name);
                case NOT_LOGISIM_PROJECT -> Messages.format(LogisimImportTexts.PROBLEM_NOT_LOGISIM, name);
                default -> Messages.format(LogisimImportTexts.PROBLEM_UNEXPECTED, name);
            };
        } else {
            message = Messages.format(LogisimImportTexts.PROBLEM_UNEXPECTED, name);
        }
        host.tell(view, file, problem, message);
    }

    /** Runs on the worker: reads and converts the file. */
    private static ImportResult load(Path file) throws CircuitFormatException {
        return ImportHost.readFile(file, input -> LogisimImporter.importFrom(input, BASE_REGISTRY));
    }

    /** The file's name without its {@code .circ}: what the window shows until the document is saved. */
    static String documentName(Path file) {
        String name = String.valueOf(file.getFileName());
        return name.toLowerCase(Locale.ROOT).endsWith(".circ") ? name.substring(0, name.length() - ".circ".length())
                : name;
    }

    private static Optional<Path> chooseFile(Component parent, Path directory) {
        return FileDialogs.chooseOpen(parent, directory, Messages.text(LogisimImportTexts.CHOOSE_TITLE),
                new FileNameExtensionFilter(Messages.text(LogisimImportTexts.CHOOSE_FILTER), "circ"));
    }
}
