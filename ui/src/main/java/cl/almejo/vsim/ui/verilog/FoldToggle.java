package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;

import javax.swing.JButton;
import javax.swing.JComponent;

/**
 * The «▸ text» link that unfolds a part of a window and turns into «▾ text»: the Verilog import's help and the Yosys
 * output of its error dialog. Unfolding makes the window fit its content again.
 */
final class FoldToggle {

    private static final String CLOSED = "▸ ";
    private static final String OPEN = "▾ ";

    private FoldToggle() {
    }

    /**
     * A link named {@code name} that shows and hides {@code folded}; {@code labelKey} is its text, after the arrow.
     * {@code folded} is hidden at first, and {@code owner} is the component the window is found from to fit it.
     */
    static JButton create(String name, String labelKey, JComponent folded, JComponent owner) {
        JButton toggle = new LinkButton(label(false, labelKey), name);
        folded.setVisible(false);
        toggle.addActionListener(action -> {
            folded.setVisible(!folded.isVisible());
            toggle.setText(label(folded.isVisible(), labelKey));
            DialogButtons.repack(owner);
        });
        return toggle;
    }

    private static String label(boolean open, String labelKey) {
        return (open ? OPEN : CLOSED) + Messages.text(labelKey);
    }
}
