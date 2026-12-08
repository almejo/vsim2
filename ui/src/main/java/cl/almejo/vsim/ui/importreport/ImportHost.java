package cl.almejo.vsim.ui.importreport;

import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.importing.ImportResult;
import cl.almejo.vsim.ui.app.DaemonThreads;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * What every file import (Logisim, Yosys JSON) shares: the window lookup, the dialogs, the threads and the delay of its
 * {@link ImportJob}, and the three things an import ends in: the document opened with its report ({@link #show}), a
 * problem told to the user ({@link #tell}), and a file read off the worker ({@link #readFile}). Tests give it fakes for
 * every part, as they do for the dialogs.
 *
 * @param windowOf    the window commands of a view (production: {@link #commandsOf})
 * @param dialogs     the seam through which the import talks to the user
 * @param worker      where the file is read and converted (never the event thread)
 * @param eventThread where the worker's answer is brought back to
 * @param delayer     times the progress dialog's appearance
 * @param texts       the importer's own bundle keys for the report and the problems
 */
public record ImportHost(Function<Component, Optional<WindowCommands>> windowOf, ImportDialogs dialogs,
                         Executor worker, Executor eventThread, Delayer delayer, Texts texts) {

    private static final Logger LOGGER = LoggerFactory.getLogger(ImportHost.class);

    /**
     * The bundle keys an importer gives: the report's title and its summary (which gets the window's name and the
     * note count), and the title of the problem dialogs.
     */
    public record Texts(String reportTitleKey, String reportSummaryKey, String problemTitleKey) {
    }

    /** Reads a file's stream into a {@code T}; runs on the worker. */
    @FunctionalInterface
    public interface StreamReader<T> {
        T read(InputStream input) throws CircuitFormatException;
    }

    /** The real thing: the progress dialog says {@code progressTextKey}; one daemon thread named {@code threadName}. */
    public static ImportHost swing(String progressTextKey, String threadName, Texts texts) {
        return new ImportHost(ImportHost::commandsOf, new SwingImportDialogs(progressTextKey),
                DaemonThreads.single(threadName), SwingUtilities::invokeLater, Delayer.swing(), texts);
    }

    /** The window commands of the window that contains {@code component}; none for a view in no window. */
    public static Optional<WindowCommands> commandsOf(Component component) {
        return SwingUtilities.getWindowAncestor(component) instanceof WindowCommands commands
                ? Optional.of(commands) : Optional.empty();
    }

    /** An outcome that runs {@code imported} or {@code failed}: for the jobs that need no class of their own. */
    public static <T> ImportJob.Outcome<T> outcome(BiConsumer<Path, T> imported,
                                                   BiConsumer<Path, Exception> failed) {
        return new ImportJob.Outcome<>() {
            @Override
            public void imported(Path file, T result) {
                imported.accept(file, result);
            }

            @Override
            public void failed(Path file, Exception problem) {
                failed.accept(file, problem);
            }
        };
    }

    /**
     * Opens {@code reader}'s file and reads it; an {@code IOException} becomes a {@link CircuitFormatException} of
     * reason {@code READ_ERROR}, as the dialogs expect.
     */
    public static <T> T readFile(Path file, StreamReader<T> reader) throws CircuitFormatException {
        try (InputStream input = Files.newInputStream(file)) {
            return reader.read(input);
        } catch (IOException exception) {
            throw new CircuitFormatException(CircuitFormatException.Reason.READ_ERROR, exception.toString(),
                    exception);
        }
    }

    /**
     * Opens {@code result}'s document as a new unsaved one named {@code windowName}, and lists its notes in a report
     * when there are some. {@code mainCircuit} is the circuit the notes call the main one. When no window can show
     * the document the user is told, so the import never vanishes silently.
     */
    public void show(EditorView requester, ImportResult result, String windowName, String mainCircuit) {
        Optional<WindowCommands> window = windowOf.apply(requester);
        Optional<EditorView> shown = window.flatMap(commands -> commands.showUntitled(result.document(), windowName));
        if (shown.isEmpty()) {
            problem(requester, Messages.format(ImportReportTexts.NO_WINDOW, windowName));
            return;
        }
        // The report names and goes to the parts of the window that shows the new document.
        ReportHost host = new EditorReportHost(shown);
        ImportReport report = ImportReport.of(result.notes(), host, mainCircuit);
        if (report.isEmpty()) {
            // Only information (the tunnels): a line in the status bar, no window to close.
            if (!report.information().isEmpty()) {
                dialogs.notice(shown.get(), String.join("  ", report.information()));
            }
        } else {
            // The requester window may be gone (a pristine one is replaced by the new document): the new one's.
            dialogs.report(shown.get(), Messages.text(texts.reportTitleKey()),
                    Messages.format(texts.reportSummaryKey(), windowName, report.noteCount()), report, host);
        }
    }

    /** Tells the user {@code message} under the importer's problem title, with no technical details. */
    public void problem(Component parent, String message) {
        dialogs.problem(parent, Messages.text(texts.problemTitleKey()), message, "");
    }

    /** Logs {@code problem} and tells the user {@code message}, with the technical details a report needs. */
    public void tell(Component parent, Path file, Exception problem, String message) {
        LOGGER.warn("Could not import {}", file, problem);
        String details = problem.getMessage() + (problem.getCause() == null ? "" : "\n" + problem.getCause());
        dialogs.problem(parent, Messages.text(texts.problemTitleKey()), message, details);
    }
}
