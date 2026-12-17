package cl.almejo.vsim.core.pixels;

/**
 * The points written outside the image since it was last cleared: how many, and the coordinates of the last one, each
 * {@link #UNKNOWN} when it had a bit in Z or in conflict (a point that landed nowhere is never hidden).
 */
public record OutOfRange(long count, int lastX, int lastY) {

    /** The coordinate of a point whose X or Y was not all 0 and 1. */
    public static final int UNKNOWN = -1;
    /** No point outside. */
    public static final OutOfRange NONE = new OutOfRange(0, UNKNOWN, UNKNOWN);

    /** One point more, at {@code x}, {@code y}. */
    public OutOfRange plus(int x, int y) {
        return new OutOfRange(count + 1, x, y);
    }
}
