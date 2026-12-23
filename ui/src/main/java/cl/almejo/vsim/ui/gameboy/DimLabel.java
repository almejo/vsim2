package cl.almejo.vsim.ui.gameboy;

import javax.swing.JLabel;
import javax.swing.UIManager;
import java.awt.Color;

/** A label in a quieter colour: halfway to the background, read from the look and feel when painted. */
final class DimLabel extends JLabel {

    private static final double DIM_SHARE = 0.4;

    DimLabel(String text) {
        super(text);
    }

    @Override
    public Color getForeground() {
        Color text = UIManager.getColor("Label.foreground");
        Color background = UIManager.getColor("Panel.background");
        if (text == null || background == null) {
            return super.getForeground();
        }
        return new Color(mix(text.getRed(), background.getRed()), mix(text.getGreen(), background.getGreen()),
                mix(text.getBlue(), background.getBlue()));
    }

    private static int mix(int text, int background) {
        return (int) Math.round(text + (background - text) * DIM_SHARE);
    }
}
