package cl.almejo.vsim.ui.gameboy;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Font;
import java.util.List;

/** The rows of a register table in «Propiedades» (address, name, value, and the meaning under them). */
final class RegisterTableRows {

    private static final float VALUE_FONT_SIZE = 12f;
    private static final float MEANING_FONT_SHARE = 0.92f;

    private RegisterTableRows() {
    }

    /** The monospaced font of the addresses and values, at the interface's size. */
    static Font monospaced() {
        return new Font(Font.MONOSPACED, Font.PLAIN, UIScale.scale(Math.round(VALUE_FONT_SIZE)));
    }

    /** Adds the three-column row of a register to {@code table} and keeps its value and meaning labels in the lists. */
    static void add(JPanel table, String address, String name, List<JLabel> values, List<JLabel> meanings) {
        Font monospaced = monospaced();
        JLabel addressLabel = new DimLabel(address);
        addressLabel.setFont(monospaced);
        table.add(addressLabel, "gaptop 4");
        table.add(new JLabel(name), "gaptop 4");
        JLabel value = new JLabel();
        value.setFont(monospaced.deriveFont(Font.BOLD));
        values.add(value);
        table.add(value, "gaptop 4");
        JLabel meaning = new DimLabel("");
        meaning.setFont(meaning.getFont().deriveFont(meaning.getFont().getSize2D() * MEANING_FONT_SHARE));
        meanings.add(meaning);
        table.add(meaning, "skip 1, span 2");
    }
}
