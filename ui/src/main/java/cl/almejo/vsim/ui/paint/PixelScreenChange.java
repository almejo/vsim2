package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.pixels.PixelImage;

import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.Optional;

/**
 * What of a pixel screen looks different from one of its states to another: the rows somebody wrote, its cursor and
 * its mark of points outside, not its body nor its pins. While a game runs the screen changes on every frame.
 */
public final class PixelScreenChange {

    private PixelScreenChange() {
    }

    /**
     * The box around it in document pixels, for {@code component} of {@code type} (with its parameters) seen at
     * {@code zoom}; empty when both states look the same, and the whole part when its image is not of the size its
     * parameters say.
     */
    public static Optional<Rectangle2D> between(PixelScreenState before, PixelScreenState after, ComponentType type,
                                                Component component, double zoom) {
        Map<String, Object> resolved = type.resolveParameters(component.parameters());
        boolean shown = PixelScreenLayout.shownState(before, resolved).isPresent()
                && PixelScreenLayout.shownState(after, resolved).isPresent();
        if (!shown) {
            return Optional.of(ComponentDrawing.documentBounds(type, component));
        }
        Rectangle2D changed = writtenRows(before.image(), after.image(), resolved);
        if (Boolean.TRUE.equals(resolved.get(PixelScreenTypes.SHOW_CURSOR))) {
            changed = around(changed, cursorMove(before, after, resolved, zoom));
        }
        if (PixelScreenLayout.hasPointsOutside(before) != PixelScreenLayout.hasPointsOutside(after)) {
            changed = around(changed, PixelScreenLayout.outsideMark(type, zoom));
        }
        return changed.isEmpty() ? Optional.empty() : Optional.of(PartTransform.placement(type, component)
                .createTransformedShape(changed).getBounds2D());
    }

    private static Rectangle2D writtenRows(PixelImage before, PixelImage after, Map<String, Object> resolved) {
        int first = 0;
        int end = after.height();
        while (first < end && before.rowIdentity(first) == after.rowIdentity(first)) {
            first++;
        }
        while (end > first && before.rowIdentity(end - 1) == after.rowIdentity(end - 1)) {
            end--;
        }
        Rectangle image = PixelScreenLayout.image(resolved);
        int side = PixelScreenLayout.pixelSide(resolved);
        return new Rectangle(image.x, image.y + first * side, image.width, (end - first) * side);
    }

    private static Rectangle2D cursorMove(PixelScreenState before, PixelScreenState after,
                                          Map<String, Object> resolved, double zoom) {
        if (before.cursorColumn() == after.cursorColumn() && before.cursorRow() == after.cursorRow()) {
            return new Rectangle();
        }
        return around(PixelScreenLayout.cursor(resolved, before, zoom),
                PixelScreenLayout.cursor(resolved, after, zoom));
    }

    /** The box around both, of which an empty one does not count. */
    private static Rectangle2D around(Rectangle2D first, Rectangle2D second) {
        if (first.isEmpty()) {
            return second;
        }
        return second.isEmpty() ? first : first.createUnion(second);
    }
}
