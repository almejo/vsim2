package cl.almejo.vsim.ui.canvas;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * The few rectangles of a pane to paint again, from the many places where something changed: each piece costs a walk
 * of the circuit besides its pixels, so places that overlap or lie close become one piece. Everything added is inside
 * some piece.
 */
final class RepaintPieces {

    /** Pieces painted at most in one frame. */
    static final int MAXIMUM = 8;
    /** What a piece costs besides its pixels, in pixels: about a square of 130 on a side. */
    private static final long PIECE_COST = 16_000;

    private final Rectangle pane;
    private final List<Rectangle> pieces = new ArrayList<>();

    /** Pieces inside {@code pane}; what lies outside it is not seen. */
    RepaintPieces(Rectangle pane) {
        this.pane = new Rectangle(pane);
    }

    /** {@code place} changed: it joins the piece that grows least by it, or is a new one. */
    void add(Rectangle place) {
        Rectangle added = place.intersection(pane);
        while (!added.isEmpty()) {
            int closest = closestTo(added);
            if (closest < 0 || pieces.size() < MAXIMUM && growth(pieces.get(closest), added) > PIECE_COST) {
                pieces.add(added);
                return;
            }
            Rectangle joined = pieces.get(closest);
            if (joined.contains(added)) {
                return;
            }
            pieces.remove(closest);
            added = joined.union(added); // larger now, it may reach another piece
        }
    }

    private int closestTo(Rectangle place) {
        int closest = -1;
        long least = Long.MAX_VALUE;
        for (int index = 0; index < pieces.size(); index++) {
            long growth = growth(pieces.get(index), place);
            if (growth < least) {
                least = growth;
                closest = index;
            }
        }
        return closest;
    }

    /** The pixels painted for nothing (or twice less, when negative) if the two were one piece. */
    private static long growth(Rectangle first, Rectangle second) {
        return areaOf(first.union(second)) - areaOf(first) - areaOf(second);
    }

    private static long areaOf(Rectangle rectangle) {
        return (long) rectangle.width * rectangle.height;
    }

    List<Rectangle> pieces() {
        return List.copyOf(pieces);
    }

    /** Whether painting the whole pane costs about the same: the pieces take more than half of it. */
    boolean takeMostOfThePane() {
        return 2 * pieces.stream().mapToLong(RepaintPieces::areaOf).sum() > areaOf(pane);
    }
}
