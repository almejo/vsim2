package cl.almejo.vsim.ui.minimap;

/**
 * The map's three sizes (the ⤢ button cycles them): the largest box in logical pixels, and the largest share of the
 * pane it may take, so a quarter pane of a split view never drowns under a large map.
 */
public enum MapSize {
    SMALL(150, 90, 0.22),
    MEDIUM(220, 140, 0.30),
    LARGE(460, 300, 0.50);

    private final int width;
    private final int height;
    private final double maximumShare;

    MapSize(int width, int height, double maximumShare) {
        this.width = width;
        this.height = height;
        this.maximumShare = maximumShare;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** The largest fraction of the pane's width (and of its height) the map may take. */
    public double maximumShare() {
        return maximumShare;
    }

    /** The size ⤢ goes to: small, medium, large, then small again. */
    public MapSize next() {
        MapSize[] sizes = values();
        return sizes[(ordinal() + 1) % sizes.length];
    }
}
