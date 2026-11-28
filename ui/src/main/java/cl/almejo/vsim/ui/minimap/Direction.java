package cl.almejo.vsim.ui.minimap;

/** One of the eight ways the circuit can lie off the view; the arrows sit at the matching side or corner. */
public enum Direction {
    NORTH(0, -1), NORTH_EAST(1, -1), EAST(1, 0), SOUTH_EAST(1, 1), SOUTH(0, 1), SOUTH_WEST(-1, 1), WEST(-1, 0),
    NORTH_WEST(-1, -1);

    private final int horizontal;
    private final int vertical;

    Direction(int horizontal, int vertical) {
        this.horizontal = horizontal;
        this.vertical = vertical;
    }

    /** -1 toward the left, 1 toward the right, 0 neither. */
    public int horizontal() {
        return horizontal;
    }

    /** -1 toward the top, 1 toward the bottom, 0 neither. */
    public int vertical() {
        return vertical;
    }

    /** The direction for the two signs, which must not both be 0. */
    public static Direction of(int horizontal, int vertical) {
        for (Direction direction : values()) {
            if (direction.horizontal == horizontal && direction.vertical == vertical) {
                return direction;
            }
        }
        throw new IllegalArgumentException("no direction for " + horizontal + "," + vertical);
    }
}
