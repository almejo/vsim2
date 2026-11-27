package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.panels.ModalDialogs;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import java.awt.Dialog;
import java.util.List;

/** The real answer of «¿Qué máquina es?»: a message with the sentences, or the dialog with the machine read. */
final class MachineInferenceScreen {

    private static final int SENTENCE_COLUMNS = 56;

    private MachineInferenceScreen() {
    }

    /** The application's: Swing dialogs over the view. */
    static MachineInferenceEntry.Screen dialogs() {
        return new MachineInferenceEntry.Screen() {
            @Override
            public void refuse(EditorView view, List<String> sentences) {
                showRefusal(view, sentences);
            }

            @Override
            public void offer(EditorView view, MachineInferenceModel model, Runnable create) {
                showMachine(view, model, create);
            }
        };
    }

    private static void showRefusal(EditorView view, List<String> sentences) {
        JTextArea text = new JTextArea(String.join("\n\n", sentences));
        text.setEditable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setColumns(SENTENCE_COLUMNS);
        text.setRows(Math.min(8, 2 * sentences.size()));
        JOptionPane.showMessageDialog(view, text, Messages.text("machine.infer.refusedTitle"),
                JOptionPane.INFORMATION_MESSAGE);
    }

    /** The dialog, once made: what the panel's buttons and the close box close. */
    private static final class Closing {
        private JDialog dialog;

        void close() {
            dialog.dispose();
        }
    }

    private static void showMachine(EditorView view, MachineInferenceModel model, Runnable create) {
        Closing closing = new Closing();
        MachineInferencePanel panel = new MachineInferencePanel(model, () -> view.services().appearance().scheme(),
                () -> {
                    closing.close();
                    create.run();
                }, closing::close);
        closing.dialog = ModalDialogs.over(view, Messages.text("machine.infer.title"),
                Dialog.ModalityType.DOCUMENT_MODAL, closing::close);
        closing.dialog.setContentPane(DialogButtons.scrolling(panel));
        DialogButtons.install(closing.dialog.getRootPane(), panel.createButton(), panel.cancelButton());
        closing.dialog.pack();
        DialogButtons.fitToScreen(closing.dialog);
        closing.dialog.setLocationRelativeTo(view);
        closing.dialog.setVisible(true);
    }
}
