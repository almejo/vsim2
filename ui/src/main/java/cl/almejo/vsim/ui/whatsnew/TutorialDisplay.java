package cl.almejo.vsim.ui.whatsnew;

/** Where the tutorial's panel is shown: a window in the application, a fake in tests (as {@code TruthTableDisplay}). */
interface TutorialDisplay {

    /** Shows {@code panel} in a window of its own, non-modal, over the editor's window. */
    void open(TutorialPanel panel);

    /** Sets the title of the open window (nothing when there is none). */
    void setTitle(String title);

    /** Brings the open window to the front, on the page it shows (nothing when there is none). */
    void toFront();

    /** Closes the window (nothing when there is none). */
    void close();

    boolean isOpen();
}
