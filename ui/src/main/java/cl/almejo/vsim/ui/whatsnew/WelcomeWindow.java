package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.panels.WindowEvents;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.Dialog;
import java.awt.Window;

/**
 * The welcome of «Primeros pasos»: a small non-modal dialog centred over the editor's window, around a
 * {@link TutorialWelcome}. A thin shell, never created in tests (the feature talks to {@link WelcomeDisplay}). Its
 * close box and Esc are «Más tarde»; Enter is «Empezar ›».
 */
final class WelcomeWindow implements WelcomeDisplay {

    private JDialog dialog;

    @Override
    public void open(TutorialWelcome welcome, EditorView over) {
        close();
        Window owner = SwingUtilities.getWindowAncestor(over);
        JDialog shown = new JDialog(owner, welcome.title(), Dialog.ModalityType.MODELESS);
        shown.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        shown.addWindowListener(WindowEvents.onClosing(welcome::later));
        shown.setContentPane(welcome);
        ModalDialogs.closeOnEscape(shown.getRootPane(), welcome::later);
        shown.getRootPane().setDefaultButton(welcome.startButton());
        shown.pack();
        shown.setLocationRelativeTo(owner);
        DialogButtons.fitToScreen(shown);
        welcome.whenSizeChanges(() -> packInsideTheScreen(shown));
        shown.addWindowListener(WindowEvents.onOpened(() -> welcome.startButton().requestFocusInWindow()));
        dialog = shown;
        shown.setVisible(true);
    }

    /** Its new size (another wrap, interface size or look), never past the screen's usable area. */
    private static void packInsideTheScreen(JDialog shown) {
        shown.pack();
        DialogButtons.fitToScreen(shown);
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
