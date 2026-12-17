package cl.almejo.vsim.ui.paint;

/**
 * How the points of one side of a resized picture cover the pixels of the original's: for each point, the pixels it
 * touches and how much of it each one takes, in parts of {@link #WHOLE} that always add up to it.
 */
final class AxisAverage {

    /** The weights of a point add up to this. */
    static final int WHOLE = 256;

    private final int[] first;
    /** Where the weights of each point start in {@link #weights}, and where the last one's end. */
    private final int[] starts;
    private final int[] weights;

    /** {@code pixels} of the original shown in {@code points}. */
    AxisAverage(int pixels, int points) {
        first = new int[points];
        starts = new int[points + 1];
        for (int point = 0; point < points; point++) {
            first[point] = (int) ((long) point * pixels / points);
            int end = Math.ceilDiv((point + 1) * pixels, points);
            starts[point + 1] = starts[point] + end - first[point];
        }
        weights = new int[starts[points]];
        for (int point = 0; point < points; point++) {
            weigh(point, pixels, points);
        }
    }

    /** In units of 1 / {@code points} of a pixel, a point is {@code pixels} long and a pixel {@code points}. */
    private void weigh(int point, int pixels, int points) {
        long start = (long) point * pixels;
        long covered = 0;
        for (int index = starts[point]; index < starts[point + 1]; index++) {
            long pixelEnd = (long) (first[point] + index - starts[point] + 1) * points;
            long reached = Math.min(pixelEnd - start, pixels) * WHOLE / pixels;
            weights[index] = (int) (reached - covered);
            covered = reached;
        }
    }

    /** Whether every point is inside one pixel, as when the picture is a whole number of times larger. */
    boolean isSharp() {
        return weights.length == first.length;
    }

    /** The first pixel {@code point} touches. */
    int first(int point) {
        return first[point];
    }

    /** How many pixels {@code point} touches. */
    int count(int point) {
        return starts[point + 1] - starts[point];
    }

    /** How much of {@code point} its pixel {@code first(point) + index} takes. */
    int weight(int point, int index) {
        return weights[starts[point] + index];
    }
}
