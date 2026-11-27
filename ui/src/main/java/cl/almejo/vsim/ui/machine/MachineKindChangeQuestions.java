package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.util.function.Supplier;

/**
 * How «⇄ Pasar a Mealy» / «⇄ Pasar a Moore» shows its preview and hears the answer: a dialog with before and after
 * miniatures and the preview's lines. Tests answer with a lambda instead of showing a dialog.
 */
@FunctionalInterface
interface MachineKindChangeQuestions {

    /** Asks whether to accept {@code preview}; true for Aceptar, false for Cancelar or a closed dialog. */
    boolean accept(Component parent, KindChangePreview preview, boolean toMealy);

    /** Swing's dialog over {@code parent}, its colours read from {@code scheme} when the miniatures paint. */
    static MachineKindChangeQuestions dialog(Supplier<ColorScheme> scheme) {
        return (parent, preview, toMealy) -> showDialog(parent, preview, toMealy, scheme);
    }

    private static boolean showDialog(Component parent, KindChangePreview preview, boolean toMealy,
                                      Supplier<ColorScheme> scheme) {
        String accept = Messages.text("machine.kindChange.accept");
        String[] options = {accept, Messages.text("dialog.cancel")};
        int chosen = JOptionPane.showOptionDialog(parent, MachineKindChangePanel.of(preview, toMealy, scheme),
                Messages.text(toMealy ? "machine.kindChange.title.toMealy" : "machine.kindChange.title.toMoore"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, accept);
        return chosen == 0;
    }
}
