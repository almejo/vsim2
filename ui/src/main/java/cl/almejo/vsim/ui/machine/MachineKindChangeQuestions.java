package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.panels.ModalDialogs;

import javax.swing.JButton;
import javax.swing.JDialog;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Window;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * How «⇄ Pasar a Mealy» / «⇄ Pasar a Moore» shows its preview and hears the answer: a resizable dialog with before
 * and after miniatures side by side and the preview's lines, sized for the screen VSim's window is on
 * ({@link MachineKindChangeSizing}) and centred on that window like the other dialogs (not on the button in
 * Propiedades), Aceptar on the left and Cancelar on the right ({@link DialogButtons}). Tests answer with a lambda
 * instead of showing a dialog.
 */
@FunctionalInterface
interface MachineKindChangeQuestions {

    /** Asks whether to accept {@code preview}; true for Aceptar, false for Cancelar or a closed dialog. */
    boolean accept(Component parent, KindChangePreview preview);

    /** Swing's dialog over {@code parent}'s window, its colours read from {@code scheme} when the miniatures paint. */
    static MachineKindChangeQuestions dialog(Supplier<ColorScheme> scheme) {
        return (parent, preview) -> showDialog(parent, preview, scheme);
    }

    /** What the dialog is centred on: the window {@code parent} is in (its outermost container), never the button. */
    static Component anchorOf(Component parent) {
        Component anchor = parent;
        while (!(anchor instanceof Window) && anchor.getParent() != null) {
            anchor = anchor.getParent();
        }
        return anchor;
    }

    private static boolean showDialog(Component parent, KindChangePreview preview, Supplier<ColorScheme> scheme) {
        AtomicBoolean accepted = new AtomicBoolean();
        JButton accept = new JButton(Messages.text("machine.kindChange.accept"));
        JButton cancel = new JButton(Messages.text("dialog.cancel"));
        JDialog dialog = ModalDialogs.over(parent, Messages.text(switch (preview.direction()) {
            case TO_MEALY -> "machine.kindChange.title.toMealy";
            case TO_MOORE -> "machine.kindChange.title.toMoore";
        }), Dialog.ModalityType.DOCUMENT_MODAL, cancel::doClick);
        accept.addActionListener(event -> {
            accepted.set(true);
            dialog.dispose();
        });
        cancel.addActionListener(event -> dialog.dispose());
        MachineKindChangePanel.Parts parts = MachineKindChangePanel.build(preview, scheme);
        DialogButtons.assemble(dialog, parts.panel(), accept, cancel);
        Component anchor = anchorOf(parent);
        DialogButtons.usableArea(anchor).ifPresent(usable -> MachineKindChangeSizing.fit(dialog.getContentPane(),
                parts, MachineKindChangeSizing.room(usable, dialog.getInsets())));
        dialog.pack();
        dialog.setLocationRelativeTo(anchor);
        DialogButtons.fitToScreen(dialog);
        dialog.setVisible(true);
        return accepted.get();
    }
}
