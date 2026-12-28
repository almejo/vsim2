package cl.almejo.vsim.ui.paint;

import java.awt.Graphics2D;

/**
 * The drawing of a part's icon when the part itself, shrunk, would not be recognised: a few thick strokes on a square
 * of {@value #SIZE} units, which {@link ComponentIcon} scales to the icon's size. A painter offers one with {@link
 * ComponentPainter#iconDrawing()}.
 */
@FunctionalInterface
public interface IconDrawing {

    /** The side of the square an icon is drawn on, in units. */
    double SIZE = 24;

    /** Draws the icon in the colours of {@code scheme}, given at every paint. */
    void paint(Graphics2D graphics, ColorScheme scheme);
}
