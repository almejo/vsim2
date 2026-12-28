package cl.almejo.vsim.ui.paint;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.Icon;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * A square icon drawn as vector shapes (no font glyph, no picture) on a grid of its own units, which grows with the
 * interface size. A subclass reads its colours from the theme or the colour scheme at paint time, never cached.
 */
public abstract class VectorIcon implements Icon {

    private final int size;
    private final double units;
    private final boolean growsWithInterface;

    /** An icon {@code size} pixels wide before UI scaling, drawn on a square of {@code units} units. */
    protected VectorIcon(int size, double units) {
        this(size, units, true);
    }

    /** As the other one; an owner that lays itself out in fixed pixels asks for one that does not grow. */
    protected VectorIcon(int size, double units, boolean growsWithInterface) {
        this.size = size;
        this.units = units;
        this.growsWithInterface = growsWithInterface;
    }

    /** The side of an icon {@code size} pixels wide at the interface size of now. */
    static int scaledSide(int size) {
        return UIScale.scale(size);
    }

    @Override
    public final int getIconWidth() {
        return growsWithInterface ? scaledSide(size) : size;
    }

    @Override
    public final int getIconHeight() {
        return getIconWidth();
    }

    @Override
    public final void paintIcon(Component owner, Graphics graphics, int x, int y) {
        Graphics2D local = (Graphics2D) graphics.create();
        try {
            local.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            local.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            local.translate(x, y);
            double scale = getIconWidth() / units;
            local.scale(scale, scale);
            paintDrawing(owner, local);
        } finally {
            local.dispose();
        }
    }

    /** Draws the icon in its units, for {@code owner} (the component that shows it). */
    protected abstract void paintDrawing(Component owner, Graphics2D graphics);
}
