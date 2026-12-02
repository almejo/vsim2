package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.ui.theme.ThemeColors;

import javax.swing.JButton;
import java.awt.Color;
import java.awt.Insets;

/** A button that reads as a link: no border, no fill, in the theme's accent colour (asked each time it paints). */
final class LinkButton extends JButton {

    private static final int SIDE_MARGIN = 2;

    LinkButton(String text, String name) {
        super(text);
        setName(name);
        putClientProperty("JButton.buttonType", "borderless");
        setContentAreaFilled(false);
        setMargin(new Insets(0, SIDE_MARGIN, 0, SIDE_MARGIN));
    }

    @Override
    public Color getForeground() {
        return isEnabled() ? ThemeColors.accent() : super.getForeground();
    }
}
