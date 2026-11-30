package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.panels.WindowEvents;

import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.Dialog;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;

/**
 * The «Primeros pasos» window: a non-modal dialog owned by the editor's window, around a {@link TutorialPanel}. A thin
 * shell, never created in tests (the feature talks to {@link TutorialDisplay}). Its close box and Esc do what
 * «Saltar» does, so closing it counts as seen.
 */
final class TutorialWindow implements TutorialDisplay {

    private JDialog dialog;

    @Override
    public void open(TutorialPanel panel) {
        close();
        Window owner = SwingUtilities.getWindowAncestor(panel.view());
        JDialog shown = new JDialog(owner, panel.windowTitle(), Dialog.ModalityType.MODELESS);
        shown.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        shown.addWindowListener(WindowEvents.onClosing(panel::skip));
        shown.setContentPane(panel);
        ModalDialogs.closeOnEscape(shown.getRootPane(), panel::skip);
        shown.getRootPane().setDefaultButton(panel.primaryButton());
        shown.pack();
        // the interface size changed, the text wrapped otherwise than measured, or the welcome gave way to step 1
        panel.whenSizeChanges(() -> packAroundItsCentre(shown));
        shown.setLocationRelativeTo(owner);
        shown.addWindowListener(WindowEvents.onOpened(() -> panel.primaryButton().requestFocusInWindow()));
        dialog = shown;
        shown.setVisible(true);
    }

    /** Fits {@code shown} to its content again, keeping its centre where it was (never off the screen's top-left). */
    private static void packAroundItsCentre(JDialog shown) {
        Point centre = new Point(shown.getX() + shown.getWidth() / 2, shown.getY() + shown.getHeight() / 2);
        shown.pack();
        if (shown.isShowing()) {
            Rectangle screen = shown.getGraphicsConfiguration().getBounds();
            shown.setLocation(Math.max(screen.x, centre.x - shown.getWidth() / 2),
                    Math.max(screen.y, centre.y - shown.getHeight() / 2));
        }
    }

    @Override
    public void setTitle(String title) {
        if (dialog != null) {
            dialog.setTitle(title);
        }
    }

    @Override
    public void toFront() {
        if (dialog != null) {
            dialog.toFront();
        }
    }

    @Override
    public void close() {
        if (dialog != null) {
            dialog.dispose();
            dialog = null;
        }
    }

    @Override
    public boolean isOpen() {
        return dialog != null && dialog.isDisplayable();
    }
}
