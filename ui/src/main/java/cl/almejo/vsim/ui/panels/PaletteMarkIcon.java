package cl.almejo.vsim.ui.panels;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.Icon;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * A small mark of the palette drawn as a vector shape (no font glyph) on a square of {@value #SIZE} units, which grows
 * with the interface size. The marks read their colours from the current theme at paint time, never cached.
 */
abstract class PaletteMarkIcon implements Icon {

    /** The side of the square, in pixels before UI scaling. */
    static final int SIZE = 18;

    @Override
    public final int getIconWidth() {
        return UIScale.scale(SIZE);
    }

    @Override
    public final int getIconHeight() {
        return UIScale.scale(SIZE);
    }

    @Override
    public final void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D drawing = (Graphics2D) graphics.create();
        try {
            drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            drawing.translate(x, y);
            double scale = (double) getIconWidth() / SIZE;
            drawing.scale(scale, scale);
            paintMark(component, drawing);
        } finally {
            drawing.dispose();
        }
    }

    /** Draws the mark on the square of {@link #SIZE} units, for the row of {@code component}. */
    abstract void paintMark(Component component, Graphics2D graphics);
}
