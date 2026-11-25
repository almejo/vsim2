package cl.almejo.vsim.ui.minimap;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Objects;

/**
 * Where the map (or its collapsed button) sits inside a pane, worked out from the shared {@link MapPlacement}: a
 * corner plus an offset, so a map dropped near the bottom-right keeps its distance from that corner when the window
 * grows. Pure arithmetic in the pane's logical pixels, no Swing state: the handle asks it on every layout.
 *
 * <p>Sizes (the picture, the «Mapa» bar, the button) grow with the interface size; distances (offsets, the snap
 * radius) are the user's own and are not scaled.
 */
public final class MapPlace {

    /** A drop whose two distances to a corner are both under this snaps into that corner (spec §1). */
    public static final int SNAP_DISTANCE = 80;
    /** The «Mapa» bar above the picture, at 100 % interface size: title, ⤢ and «–». */
    public static final int BAR_HEIGHT = 22;
    /** The collapsed map: a square button, at 100 % interface size. */
    public static final int BUTTON_SIZE = 32;
    /* The picture never shrinks under this with the pane's share (the mockup's 110 × 66), unless the pane itself is
       smaller: a split quarter pane still gets a map one can aim at. */
    private static final int MINIMUM_PICTURE_WIDTH = 110;
    private static final int MINIMUM_PICTURE_HEIGHT = 66;

    private final MapPlacement placement;
    private final double interfaceScale;
    private final Rectangle presentPanel;

    /** {@code interfaceScale} is the interface size as a factor (1.0 at 100 %, FlatLaf's user scale factor). */
    public MapPlace(MapPlacement placement, double interfaceScale) {
        this(placement, interfaceScale, new Rectangle());
    }

    private MapPlace(MapPlacement placement, double interfaceScale, Rectangle presentPanel) {
        this.placement = Objects.requireNonNull(placement, "placement");
        if (!(interfaceScale > 0)) {
            throw new IllegalArgumentException("interface scale must be positive: " + interfaceScale);
        }
        this.interfaceScale = interfaceScale;
        this.presentPanel = new Rectangle(presentPanel);
    }

    /** The saved place; never the temporary swap {@link #avoiding} makes. */
    public MapPlacement placement() {
        return placement;
    }

    /**
     * The same place, except that while the AI's «Presentar» panel covers the map it shows in the other corner of the
     * same side (bottom-right to bottom-left). Not saved: {@link #placement()} stays as it was.
     */
    public MapPlace avoiding(Rectangle presentPanelArea) {
        return new MapPlace(placement, interfaceScale, Objects.requireNonNull(presentPanelArea, "presentPanelArea"));
    }

    /**
     * The open map (bar and picture) of {@code size}, or the collapsed button, in {@code pane}: at the placement's
     * corner and offset, never larger than the pane and always inside it.
     */
    public Rectangle bounds(Dimension pane, MapSize size, boolean collapsed) {
        Dimension box = collapsed ? buttonSize(pane) : mapSize(pane, size);
        Rectangle bounds = boundsAt(placement.corner(), pane, box);
        if (!presentPanel.isEmpty() && bounds.intersects(presentPanel)) {
            return boundsAt(acrossFrom(placement.corner()), pane, box);
        }
        return bounds;
    }

    /** The part of the open map's {@code mapBounds} below its «Mapa» bar, where the circuit is drawn. */
    public Rectangle pictureArea(Rectangle mapBounds) {
        int bar = Math.min(mapBounds.height, scaled(BAR_HEIGHT));
        return new Rectangle(mapBounds.x, mapBounds.y + bar, mapBounds.width, mapBounds.height - bar);
    }

    /**
     * The place after the user drops the map (or the button) with its top-left corner at {@code topLeft}: anchored to
     * the pane corner nearest to its centre with the distances it has there, or snapped into that corner at the usual
     * gap when both distances are under {@value #SNAP_DISTANCE} px. A drop half outside the pane is first pulled in.
     */
    public MapPlacement dropAt(Point topLeft, Dimension pane) {
        Rectangle dropped = clampedInto(pane, new Rectangle(topLeft, droppedSize(pane)));
        boolean right = dropped.getCenterX() > pane.width / 2.0;
        boolean bottom = dropped.getCenterY() > pane.height / 2.0;
        MapCorner corner = cornerOf(right, bottom);
        int offsetX = right ? pane.width - dropped.x - dropped.width : dropped.x;
        int offsetY = bottom ? pane.height - dropped.y - dropped.height : dropped.y;
        MapPlacement anchored = new MapPlacement(corner, Math.max(0, offsetX), Math.max(0, offsetY),
                placement.size(), placement.collapsed());
        return offsetX < SNAP_DISTANCE && offsetY < SNAP_DISTANCE ? anchored.inCorner(corner) : anchored;
    }

    /**
     * The top-left corner of a map (or button) that was at {@code start} when the press began, after the pointer moved
     * by ({@code deltaX}, {@code deltaY}): it follows the pointer and never leaves {@code pane}.
     */
    static Point draggedTopLeft(Rectangle start, double deltaX, double deltaY, Dimension pane) {
        Rectangle moved = new Rectangle((int) Math.round(start.x + deltaX), (int) Math.round(start.y + deltaY),
                start.width, start.height);
        return clampedInto(pane, moved).getLocation();
    }

    private Dimension droppedSize(Dimension pane) {
        return bounds(pane, placement.size(), placement.collapsed()).getSize();
    }

    private Dimension mapSize(Dimension pane, MapSize size) {
        int pictureWidth = pictureSide(size.width(), MINIMUM_PICTURE_WIDTH, pane.width, size.maximumShare());
        int pictureHeight = pictureSide(size.height(), MINIMUM_PICTURE_HEIGHT, pane.height, size.maximumShare());
        return new Dimension(Math.min(pane.width, pictureWidth),
                Math.min(pane.height, pictureHeight + scaled(BAR_HEIGHT)));
    }

    private int pictureSide(int preferred, int minimum, int paneSide, double maximumShare) {
        int capped = (int) Math.min(scaled(preferred), Math.floor(paneSide * maximumShare));
        return Math.max(scaled(minimum), capped);
    }

    private Dimension buttonSize(Dimension pane) {
        int side = scaled(BUTTON_SIZE);
        return new Dimension(Math.min(pane.width, side), Math.min(pane.height, side));
    }

    private Rectangle boundsAt(MapCorner corner, Dimension pane, Dimension box) {
        int x = corner.right() ? pane.width - box.width - placement.offsetX() : placement.offsetX();
        int y = corner.bottom() ? pane.height - box.height - placement.offsetY() : placement.offsetY();
        return clampedInto(pane, new Rectangle(new Point(x, y), box));
    }

    private static Rectangle clampedInto(Dimension pane, Rectangle box) {
        int x = Math.max(0, Math.min(pane.width - box.width, box.x));
        int y = Math.max(0, Math.min(pane.height - box.height, box.y));
        return new Rectangle(x, y, box.width, box.height);
    }

    private static MapCorner acrossFrom(MapCorner corner) {
        return cornerOf(!corner.right(), corner.bottom());
    }

    private static MapCorner cornerOf(boolean right, boolean bottom) {
        if (bottom) {
            return right ? MapCorner.BOTTOM_RIGHT : MapCorner.BOTTOM_LEFT;
        }
        return right ? MapCorner.TOP_RIGHT : MapCorner.TOP_LEFT;
    }

    private int scaled(int logicalPixels) {
        return (int) Math.round(logicalPixels * interfaceScale);
    }
}
