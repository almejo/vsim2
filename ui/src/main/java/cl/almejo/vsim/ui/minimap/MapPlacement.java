package cl.almejo.vsim.ui.minimap;

import java.util.Objects;

/**
 * Where the map is and how it looks, one shared preference for every pane: the {@code corner} it is anchored to,
 * the distance from that corner to the map's nearest corner in logical pixels ({@code offsetX}, {@code offsetY},
 * never negative), its {@code size} and whether it is {@code collapsed} to a button.
 */
public record MapPlacement(MapCorner corner, int offsetX, int offsetY, MapSize size, boolean collapsed) {

    /** The gap between the map and the pane's edges when it sits in a corner. */
    public static final int CORNER_GAP = 12;

    /** Bottom-right, 12 px in, medium, open. */
    public static final MapPlacement DEFAULT =
            new MapPlacement(MapCorner.BOTTOM_RIGHT, CORNER_GAP, CORNER_GAP, MapSize.MEDIUM, false);

    public MapPlacement {
        Objects.requireNonNull(corner, "corner");
        Objects.requireNonNull(size, "size");
        if (offsetX < 0 || offsetY < 0) {
            throw new IllegalArgumentException("negative map offset " + offsetX + ", " + offsetY);
        }
    }

    public MapPlacement withSize(MapSize newSize) {
        return new MapPlacement(corner, offsetX, offsetY, newSize, collapsed);
    }

    public MapPlacement withCollapsed(boolean newCollapsed) {
        return new MapPlacement(corner, offsetX, offsetY, size, newCollapsed);
    }

    /**
     * Whether {@code other} puts the map in the same place: the same corner and offsets, whatever its size or state.
     * Going there needs no glide (⤢, «–», the button's click change it at once).
     */
    public boolean samePlaceAs(MapPlacement other) {
        return corner == other.corner && offsetX == other.offsetX && offsetY == other.offsetY;
    }

    /** Snapped into {@code newCorner} at the usual gap («Mover a ▸», or a drop near a corner). */
    public MapPlacement inCorner(MapCorner newCorner) {
        return new MapPlacement(newCorner, CORNER_GAP, CORNER_GAP, size, collapsed);
    }
}
