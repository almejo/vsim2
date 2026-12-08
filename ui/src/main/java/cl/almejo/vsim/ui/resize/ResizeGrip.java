package cl.almejo.vsim.ui.resize;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ResizeSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.ui.paint.PartTransform;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/**
 * Where the «↔» tab of a resizable part is (Teclado mockup v4, {@code gripBounds}): a 14 × 8 px tab on the selection
 * outline over the corner where the moving edge meets the top, away from the pins. For the right edge it is
 * {@code (width − 9, −10, 14, 8)} in the part's own pixels (unrotated, 8 px per grid unit); for the bottom edge the
 * same tab turned a quarter, over the left end of that edge; for a corner (Task 7b) the right edge's tab mirrored under
 * the bottom-right corner. A press within 3 px of it takes it.
 */
final class ResizeGrip {

    static final double TAB_LENGTH = 14;
    static final double TAB_THICKNESS = 8;
    /** How far the tab starts before the moving edge. */
    private static final double TAB_INSET = 9;
    /** How far above the part (or left of it, for the bottom edge) the tab starts. */
    private static final double TAB_RISE = 10;
    /** The room around the tab that still takes a press (mockup: 3 px). */
    private static final double HIT_MARGIN = 3;
    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;

    private ResizeGrip() {
    }

    /** The tab in the part's own pixels, for a part of {@code size} that grows at {@code edge}. */
    static Rectangle2D localBounds(ResizeSpec.Edge edge, GridSize size) {
        return switch (edge) {
            case RIGHT -> new Rectangle2D.Double(size.width() * UNIT - TAB_INSET, -TAB_RISE, TAB_LENGTH,
                    TAB_THICKNESS);
            case BOTTOM -> new Rectangle2D.Double(-TAB_RISE, size.height() * UNIT - TAB_INSET, TAB_THICKNESS,
                    TAB_LENGTH);
        };
    }

    /**
     * The corner tab in the part's own pixels (Task 7b): the right edge's tab mirrored under the bottom-right corner,
     * {@code (width − 9, height + 2, 14, 8)}, right of the pins on the bottom edge.
     */
    static Rectangle2D cornerBounds(GridSize size) {
        return new Rectangle2D.Double(size.width() * UNIT - TAB_INSET, size.height() * UNIT + TAB_RISE - TAB_THICKNESS,
                TAB_LENGTH, TAB_THICKNESS);
    }

    /** The tab for {@code resize} on a part of {@code size}, in its own pixels. */
    static Rectangle2D localBounds(ResizeSpec resize, GridSize size) {
        return resize.isCorner() ? cornerBounds(size) : localBounds(resize.edge(), size);
    }

    /** The tab of {@code component}, whose type (with its parameters) is {@code type}, in its own pixels. */
    static Rectangle2D localBounds(Component component, ComponentType type) {
        return localBounds(type.resize().orElseThrow(), type.forComponent(component).size());
    }

    /** True when {@code gridPosition} (document grid units) is on the tab or within 3 px of it. */
    static boolean hits(Component component, ComponentType type, Point2D gridPosition) {
        Rectangle2D tab = localBounds(component, type);
        Point2D local = PartTransform.toLocal(type, component, gridPosition);
        return local.getX() >= tab.getMinX() - HIT_MARGIN && local.getX() <= tab.getMaxX() + HIT_MARGIN
                && local.getY() >= tab.getMinY() - HIT_MARGIN && local.getY() <= tab.getMaxY() + HIT_MARGIN;
    }

    /** The tab's centre in document grid units. */
    static Point2D centre(Component component, ComponentType type) {
        Rectangle2D tab = localBounds(component, type);
        return PartTransform.toDocumentGrid(type, component, new Point2D.Double(tab.getCenterX(), tab.getCenterY()));
    }
}
