package cl.almejo.vsim.ui.minimap;

/** The pane corner the map (or its collapsed button) is anchored to; its offset is measured from there. */
public enum MapCorner {
    TOP_LEFT(false, false),
    TOP_RIGHT(true, false),
    BOTTOM_LEFT(false, true),
    BOTTOM_RIGHT(true, true);

    private final boolean right;
    private final boolean bottom;

    MapCorner(boolean right, boolean bottom) {
        this.right = right;
        this.bottom = bottom;
    }

    /** Whether the corner is on the pane's right side (the offset's x is measured from the right edge). */
    public boolean right() {
        return right;
    }

    /** Whether the corner is on the pane's bottom side (the offset's y is measured from the bottom edge). */
    public boolean bottom() {
        return bottom;
    }

    /** The corner on the given sides of a pane. */
    static MapCorner of(boolean right, boolean bottom) {
        if (bottom) {
            return right ? BOTTOM_RIGHT : BOTTOM_LEFT;
        }
        return right ? TOP_RIGHT : TOP_LEFT;
    }

    /** The corner on the same top or bottom edge, on the other side of the pane. */
    MapCorner acrossSide() {
        return of(!right, bottom);
    }
}
