package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.i18n.Messages;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JLabel;

/**
 * The texts that wrap in the Game Boy parts' rows of «Propiedades»: a label wraps only when its HTML says how wide.
 * The widths are the ones that fit at the panel's usual width, also inside a tab of a «DMG-CPU». They are before the
 * interface size, and in the units of HTML, which are 1.3 pixels.
 */
public final class GameBoyWrappedText {

    /** A note under a section, or a line as wide as the rows. */
    private static final int LINE_WIDTH = 170;
    /** A register's meaning, under its name. */
    private static final int MEANING_WIDTH = 145;
    /** The same beside a range of addresses («0000–1FFF»), whose column is wider. */
    private static final int RANGE_MEANING_WIDTH = 130;
    /** A meaning in a table's last column. */
    private static final int CELL_WIDTH = 75;

    private GameBoyWrappedText() {
    }

    /** The note of the bundle key {@code key}. */
    public static JLabel note(String key) {
        return new JLabel(line(Messages.text(key)));
    }

    /** A label with {@code text} as it is when it fits in a line, and wrapped when it does not. */
    static JLabel fitted(String text) {
        JLabel label = new JLabel(text);
        JLabel wrapped = new JLabel(line(text));
        if (label.getPreferredSize().width > wrapped.getPreferredSize().width) {
            label.setText(wrapped.getText());
        }
        return label;
    }

    /** {@code html}, a line as wide as the rows, ready to be a label's text. */
    static String line(String html) {
        return wrapped(html, LINE_WIDTH);
    }

    /** {@code html}, a register's meaning, ready to be a label's text. */
    static String meaning(String html) {
        return wrapped(html, MEANING_WIDTH);
    }

    /** {@code html}, the meaning of a register written at a range of addresses, ready to be a label's text. */
    static String rangeMeaning(String html) {
        return wrapped(html, RANGE_MEANING_WIDTH);
    }

    /** {@code html}, a meaning in a table's last column, ready to be a label's text. */
    static String cell(String html) {
        return wrapped(html, CELL_WIDTH);
    }

    private static String wrapped(String html, int width) {
        return "<html><body style='width: " + UIScale.scale(width) + "px'>" + html;
    }
}
