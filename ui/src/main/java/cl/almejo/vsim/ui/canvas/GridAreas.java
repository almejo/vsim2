package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;

import java.awt.geom.Rectangle2D;

/**
 * Conversions between a drawing's own units (document pixels, a machine diagram's pixels at 100 %, or grid units
 * themselves) and whole grid units, in one place so every box that is measured in pixels is rounded the same way.
 */
public final class GridAreas {

    private GridAreas() {
    }

    /**
     * The smallest box of whole grid units that holds {@code area}, given in units of {@code unit} pixels per grid
     * unit (pass 1 for an area already in grid units): the start rounded down, the end rounded up.
     */
    public static Bounds covering(Rectangle2D area, double unit) {
        int left = (int) Math.floor(area.getMinX() / unit);
        int top = (int) Math.floor(area.getMinY() / unit);
        int right = (int) Math.ceil(area.getMaxX() / unit);
        int bottom = (int) Math.ceil(area.getMaxY() / unit);
        return new Bounds(left, top, right - left, bottom - top);
    }

    /** The inverse of {@link #covering}: {@code bounds} as an area in pixels, {@code unit} pixels per grid unit. */
    public static Rectangle2D inPixels(Bounds bounds, double unit) {
        return new Rectangle2D.Double(bounds.x() * unit, bounds.y() * unit, bounds.width() * unit,
                bounds.height() * unit);
    }

    /** The grid point nearest to the pixel ({@code pixelX}, {@code pixelY}), {@code unit} pixels per grid unit. */
    public static GridPoint nearestPoint(double pixelX, double pixelY, double unit) {
        return new GridPoint((int) Math.round(pixelX / unit), (int) Math.round(pixelY / unit));
    }
}
