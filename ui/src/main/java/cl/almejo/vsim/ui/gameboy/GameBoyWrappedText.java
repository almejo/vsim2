package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.i18n.Messages;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JLabel;

/** The texts that wrap in the Game Boy parts' rows of «Propiedades»: a label wraps only when its HTML says how wide. */
public final class GameBoyWrappedText {

    /** The widths, before the interface size, of a note under a section and of a register's meaning. */
    private static final int NOTE_WIDTH = 220;
    private static final int MEANING_WIDTH = 200;

    private GameBoyWrappedText() {
    }

    /** The note of the bundle key {@code key}. */
    public static JLabel note(String key) {
        return new JLabel(wrapped(Messages.text(key), NOTE_WIDTH));
    }

    /** {@code html}, a register's meaning, ready to be a label's text. */
    static String meaning(String html) {
        return wrapped(html, MEANING_WIDTH);
    }

    private static String wrapped(String html, int width) {
        return "<html><body style='width: " + UIScale.scale(width) + "px'>" + html;
    }
}
