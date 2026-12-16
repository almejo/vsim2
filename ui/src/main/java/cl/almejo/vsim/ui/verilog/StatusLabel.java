package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.ui.theme.ReadableColors;
import cl.almejo.vsim.ui.theme.ThemeColors;

import javax.swing.JLabel;
import java.awt.Color;

/**
 * A line of text whose colour says how things stand; the colour is asked each time it paints, so a theme change
 * recolours it.
 */
final class StatusLabel extends JLabel {

    /** How the line reads. */
    enum Tone {
        /** A remark or something still going on. */
        MUTED,
        /** All is well. */
        OK,
        /** Something is missing or failed. */
        PROBLEM
    }

    private static final Color FALLBACK_GREEN = new Color(0x2E7D32);

    private Tone tone = Tone.MUTED;

    StatusLabel() {
        putClientProperty("html.disable", Boolean.TRUE);
    }

    /** Shows {@code text} in the colour of {@code newTone}. */
    void say(Tone newTone, String text) {
        tone = newTone;
        setText(text);
    }

    Tone tone() {
        return tone;
    }

    @Override
    public Color getForeground() {
        if (tone == null) { // the constructor of JLabel asks before the field is set
            return super.getForeground();
        }
        return switch (tone) {
            case MUTED -> ReadableColors.mutedText();
            case OK -> ReadableColors.readableOn(ThemeColors.ui("Actions.Green", FALLBACK_GREEN),
                    ReadableColors.panelBackground());
            case PROBLEM -> ReadableColors.errorText();
        };
    }
}
