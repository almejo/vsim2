package cl.almejo.vsim.ui.canvas;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Things with a box each, found by the area they touch without looking at all of them: the sheet is cut in squares and
 * each square knows what reaches it. Answers in the order they were added, the order in which they are painted.
 */
final class PlaceGrid<T> {

    /** Document pixels: a few parts in each square. */
    private static final double SQUARE = 256;

    private record Square(int column, int row) {
    }

    private final List<T> things = new ArrayList<>();
    private final List<Rectangle2D> boxes = new ArrayList<>();
    private final Map<Square, List<Integer>> squares = new HashMap<>();
    private int lookedAt;

    void add(T thing, Rectangle2D box) {
        int index = things.size();
        things.add(thing);
        boxes.add(box);
        for (int row = squareOf(box.getMinY()); row <= squareOf(box.getMaxY()); row++) {
            for (int column = squareOf(box.getMinX()); column <= squareOf(box.getMaxX()); column++) {
                squares.computeIfAbsent(new Square(column, row), square -> new ArrayList<>()).add(index);
            }
        }
    }

    private static int squareOf(double coordinate) {
        return (int) Math.floor(coordinate / SQUARE);
    }

    List<T> all() {
        return things;
    }

    /** Those whose box touches {@code area}; all of them without an area. */
    List<T> touching(Rectangle2D area) {
        if (area == null) {
            lookedAt += things.size();
            return things;
        }
        BitSet candidates = candidates(area);
        lookedAt += candidates.cardinality();
        List<T> touching = new ArrayList<>();
        for (int index = candidates.nextSetBit(0); index >= 0; index = candidates.nextSetBit(index + 1)) {
            if (boxes.get(index).intersects(area)) {
                touching.add(things.get(index));
            }
        }
        return touching;
    }

    private BitSet candidates(Rectangle2D area) {
        BitSet candidates = new BitSet(things.size());
        int lastColumn = squareOf(area.getMaxX());
        int lastRow = squareOf(area.getMaxY());
        long covered = (lastColumn - squareOf(area.getMinX()) + 1L) * (lastRow - squareOf(area.getMinY()) + 1L);
        if (covered > squares.size()) {
            candidates.set(0, things.size()); // a large area: more squares than there are with something
            return candidates;
        }
        for (int row = squareOf(area.getMinY()); row <= lastRow; row++) {
            for (int column = squareOf(area.getMinX()); column <= lastColumn; column++) {
                squares.getOrDefault(new Square(column, row), List.of()).forEach(candidates::set);
            }
        }
        return candidates;
    }

    /** For tests: how many boxes were compared with an area so far. */
    int lookedAt() {
        return lookedAt;
    }
}
