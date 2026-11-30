package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.window.EditorView;

/**
 * Where the tutorial's welcome is shown: a small dialog over the editor's window in the application, a fake in tests
 * (as {@code TruthTableDisplay}). The tutorial itself lives in the right panel, never in a window of its own.
 */
interface WelcomeDisplay {

    /** Shows {@code welcome} in a small dialog of its own, non-modal, centred over {@code over}'s window. */
    void open(TutorialWelcome welcome, EditorView over);

    /** Closes the dialog (nothing when there is none). */
    void close();

    boolean isOpen();
}
