package cl.almejo.vsim.ui.importreport;


import cl.almejo.vsim.ui.window.EditorView;

import java.awt.Component;

/** The seam through which the import talks to the user; tests record instead of showing dialogs. */
public interface ImportDialogs {

    /** Why a file could not be imported: {@code message} in plain words, {@code details} technical (may be empty). */
    void problem(Component parent, String title, String message, String details);

    /**
     * The notes of an import or export that went through; {@code summary} says which file and how many notes. The
     * window does not block the editor: a line that names a part goes to it through {@code host}, which also
     * sizes itself to what it says.
     */
    void report(Component parent, String title, String summary, ImportReport report, ReportHost host);

    /**
     * {@code text}, informational only (nothing to warn about), for a moment in {@code view}'s status line instead of a
     * report window.
     */
    void notice(EditorView view, String text);

    /** The «Importando…» dialog, shown only when the import is slow. */
    ImportJob.Progress progress(Component parent);

    /** The progress dialog saying {@code text} instead of the one every import of this kind says. */
    default ImportJob.Progress progress(Component parent, String text) {
        return progress(parent);
    }
}
