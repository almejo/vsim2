package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenPinout;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.document.Component;

import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * Where a pixel screen has its image and its mark of points outside, for drawing them and for knowing what is under
 * the mouse.
 */
public final class PixelScreenLayout {

    /** The side of the mark at 100 %, and the least it has on the screen at any zoom, in logical pixels. */
    private static final double MARK_SIDE = 12;
    private static final double MARK_INSET = 3;
    /** Of the part's shorter side: however far the sheet is, the mark leaves the rest of the part in sight. */
    private static final double MARK_LARGEST_SHARE = 0.5;
    /** The cursor's line is this share of a pixel thick, up to a thickness in the part's own pixels. */
    private static final double CURSOR_SHARE = 0.25;
    private static final double CURSOR_THICKEST = 1.5;
    /** Device pixels the cursor's line has at least, so it is seen at any zoom. */
    private static final double CURSOR_LEAST_THICKNESS = 1.5;
    private static final double CURSOR_LEAST_LENGTH = 3;

    private PixelScreenLayout() {
    }

    /** A pixel of the image, from 0 at its top left corner. */
    public record Pixel(int column, int row) {
    }

    /**
     * {@code state} when it has an image of the size {@code resolved} gives: one published before a change of size is
     * not shown, nor asked about its pixels.
     */
    public static Optional<PixelScreenState> shownState(VisibleState state, Map<String, Object> resolved) {
        return state instanceof PixelScreenState screen && screen.image().width() == width(resolved)
                && screen.image().height() == height(resolved) ? Optional.of(screen) : Optional.empty();
    }

    /**
     * The pixel of {@code component}, a pixel screen of {@code type} (with its parameters), under {@code gridPosition}
     * in the circuit, whatever its rotation; empty outside its image.
     */
    public static Optional<Pixel> pixelAt(ComponentType type, Component component, Point2D gridPosition) {
        Map<String, Object> resolved = type.resolveParameters(component.parameters());
        Point2D local = PartTransform.toLocal(type, component, gridPosition);
        Rectangle image = image(resolved);
        double side = pixelSide(resolved);
        double column = Math.floor((local.getX() - image.x) / side);
        double row = Math.floor((local.getY() - image.y) / side);
        if (column < 0 || row < 0 || column >= width(resolved) || row >= height(resolved)) {
            return Optional.empty();
        }
        return Optional.of(new Pixel((int) column, (int) row));
    }

    /**
     * Whether {@code gridPosition} is on the mark that says there were points outside the image, at a zoom of
     * {@code pixelsPerGridUnit} logical pixels; never while {@code state} has none.
     */
    public static boolean isOnOutsideMark(ComponentType type, Component component, VisibleState state,
                                          Point2D gridPosition, double pixelsPerGridUnit) {
        return hasPointsOutside(state) && outsideMark(type, pixelsPerGridUnit / UNIT)
                .contains(PartTransform.toLocal(type, component, gridPosition));
    }

    static boolean hasPointsOutside(VisibleState state) {
        return state instanceof PixelScreenState screen && screen.outOfRange().count() > 0;
    }

    /**
     * The square of the mark, in the part's own pixels, with {@code zoom} logical pixels in each: at the bottom right
     * corner, under the image at 100 % and over it when it has to grow to be seen.
     */
    static Rectangle2D outsideMark(ComponentType type, double zoom) {
        double width = type.size().width() * UNIT;
        double height = type.size().height() * UNIT;
        double side = Math.min(Math.max(MARK_SIDE, MARK_SIDE / zoom), Math.min(width, height) * MARK_LARGEST_SHARE);
        return new Rectangle2D.Double(width - MARK_INSET - side, height - MARK_INSET - side, side, side);
    }

    /**
     * The line under the pixels the next write changes, in the part's own pixels, with {@code deviceScale} device
     * pixels in each; empty while the next write lands nowhere.
     */
    static Rectangle2D cursor(Map<String, Object> resolved, PixelScreenState state, double deviceScale) {
        if (state.cursorColumn() < 0) {
            return new Rectangle();
        }
        Rectangle image = image(resolved);
        int side = pixelSide(resolved);
        int pixels = PixelScreenTypes.pixelsPerWrite(resolved);
        double thickness = Math.max(CURSOR_LEAST_THICKNESS / deviceScale,
                Math.min(CURSOR_THICKEST, side * CURSOR_SHARE));
        double length = Math.max(pixels * side, CURSOR_LEAST_LENGTH / deviceScale);
        double bottom = image.y + (state.cursorRow() + 1) * side;
        return new Rectangle2D.Double(image.x + state.cursorColumn() * side, bottom - thickness, length, thickness);
    }

    /** The image in the part's own pixels: whole numbers, as a pixel takes 8, 4, 2 or 1. */
    static Rectangle image(Map<String, Object> resolved) {
        int side = pixelSide(resolved);
        return new Rectangle((int) (PixelScreenPinout.IMAGE_LEFT * UNIT), (int) (PixelScreenPinout.IMAGE_TOP * UNIT),
                width(resolved) * side, height(resolved) * side);
    }

    /** The side of a pixel in the part's own pixels. */
    static int pixelSide(Map<String, Object> resolved) {
        return (int) UNIT / PixelScreenTypes.pixelsPerUnit(resolved);
    }

    static int width(Map<String, Object> resolved) {
        return (Integer) resolved.get(PixelScreenTypes.WIDTH);
    }

    static int height(Map<String, Object> resolved) {
        return (Integer) resolved.get(PixelScreenTypes.HEIGHT);
    }
}
