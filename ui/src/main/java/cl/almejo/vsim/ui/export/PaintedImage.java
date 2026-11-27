package cl.almejo.vsim.ui.export;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.canvas.PaintPolicy;

import java.awt.Graphics2D;
import java.util.Map;
import java.util.Set;

/**
 * Something ready to be painted into any {@link Graphics2D} at a scale of 100 % times a factor: a circuit
 * ({@link CircuitImage}) or the picture of the content a view shows instead of its circuit
 * ({@link ContentImage}). What the image export and the sheets of the PDF and the printer paint.
 */
public interface PaintedImage {

    /** The painted area in grid units, margin included. */
    Bounds gridBounds();

    int width(double scale);

    int height(double scale);

    /** Fills the background and paints so the bounds' top-left corner lands on (0, 0), as the image export does. */
    void paint(Graphics2D graphics, double scale);

    /** Like {@link #paint(Graphics2D, double)} under {@code policy}. */
    default void paint(Graphics2D graphics, double scale, PaintPolicy policy) {
        paint(graphics, scale, policy, true);
    }

    /**
     * Like {@link #paint(Graphics2D, double, PaintPolicy)}; with {@code fillsBackground} false the background is left
     * as it is (a printed sheet paints what goes under the picture first).
     */
    void paint(Graphics2D graphics, double scale, PaintPolicy policy, boolean fillsBackground);

    /** This image with only {@code ids} of its elements, painted at the same place (one sheet's share). */
    PaintedImage only(Set<ElementId> ids);

    /** Where each element is drawn, in grid units; empty for an image without elements of its own. */
    Map<ElementId, Bounds> drawnBounds();
}
