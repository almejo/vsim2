package cl.almejo.vsim.ui.gameboy;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.util.Objects;
import java.util.function.Supplier;

/** A little rounded square of a legend, in the colour {@code color} gives each time it is painted (never kept). */
final class ColourSwatch extends JComponent {

    private static final int SIDE = 12;
    private static final int ARC = 3;

    private final transient Supplier<Color> color;

    ColourSwatch(Supplier<Color> color) {
        this.color = Objects.requireNonNull(color, "color");
    }

    @Override
    public Dimension getPreferredSize() {
        int side = UIScale.scale(SIDE);
        return new Dimension(side, side);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        int side = UIScale.scale(SIDE);
        graphics.setColor(color.get());
        graphics.fillRoundRect(0, 0, side, side, UIScale.scale(ARC), UIScale.scale(ARC));
    }
}
