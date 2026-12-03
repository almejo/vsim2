package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.theme.ReadableColors;

import javax.swing.JLabel;
import java.awt.Color;
import java.io.Serial;

/** A label in the theme's muted colour, read at paint time (the pin table's headings, the previews' gestures). */
class MutedLabel extends JLabel {
    @Serial
    private static final long serialVersionUID = 1L;

    MutedLabel(String text) {
        super(text);
    }

    @Override
    public Color getForeground() {
        return ReadableColors.mutedText();
    }
}
