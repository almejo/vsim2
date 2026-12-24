package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.i18n.Messages;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JLabel;

/**
 * The texts that wrap in the Game Boy parts' rows of «Propiedades»: a label wraps only when its HTML says how wide. A
 * loose part's rows have the panel's whole width; the rows of one block of a «DMG-CPU» sit inside a tab, which leaves
 * less, so they wrap narrower.
 *
 * @param noteWidth    the width of a note under a section, before the interface size
 * @param meaningWidth the width of a register's meaning, under its name
 * @param cellWidth    the width of a meaning in a table's last column; 0 leaves it on one line
 */
record GameBoyWrappedText(int noteWidth, int meaningWidth, int cellWidth) {

    static final GameBoyWrappedText IN_THE_PANEL = new GameBoyWrappedText(220, 200, 0);
    static final GameBoyWrappedText IN_A_TAB = new GameBoyWrappedText(170, 145, 75);

    /** The note of the bundle key {@code key}. */
    JLabel note(String key) {
        return new JLabel(wrapped(Messages.text(key), noteWidth));
    }

    /** {@code html}, a register's meaning, ready to be a label's text. */
    String meaning(String html) {
        return wrapped(html, meaningWidth);
    }

    /** {@code text}, a meaning in a table's last column, ready to be a label's text. */
    String cell(String text) {
        return cellWidth == 0 ? text : wrapped(text, cellWidth);
    }

    private static String wrapped(String html, int width) {
        return "<html><body style='width: " + UIScale.scale(width) + "px'>" + html;
    }
}
