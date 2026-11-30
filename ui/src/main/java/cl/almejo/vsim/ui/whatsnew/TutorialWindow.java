package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.panels.WindowEvents;

import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.Dialog;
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
        panel.whenSizeChanges(shown::pack); // the interface size changed, or the text wrapped otherwise than measured
        shown.setLocationRelativeTo(owner);
        shown.addWindowListener(WindowEvents.onOpened(() -> panel.primaryButton().requestFocusInWindow()));
        dialog = shown;
        shown.setVisible(true);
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
