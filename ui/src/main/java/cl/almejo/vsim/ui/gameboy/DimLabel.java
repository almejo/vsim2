package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.ui.theme.ReadableColors;

import javax.swing.JLabel;
import java.awt.Color;

/** A label in the quieter colour of a secondary sentence, readable on the theme, read when painted. */
final class DimLabel extends JLabel {

    DimLabel(String text) {
        super(text);
    }

    @Override
    public Color getForeground() {
        return ReadableColors.mutedText();
    }
}
