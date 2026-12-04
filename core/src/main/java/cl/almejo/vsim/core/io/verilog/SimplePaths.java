package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.placement.GridOccupancy;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import static cl.almejo.vsim.core.io.verilog.TunnelPlacer.TUNNEL_SEARCH;

/**
 * The wires the Verilog layout tries before searching: from a pin right of its driver, a straight or Z-shaped one;
 * from a pin behind its driver, a short tap down to its net's loop under the parts, or a loop of its own. They are
 * quick (a few lines read once, no search) and read well; the router only looks for the rest.
 */
final class SimplePaths {

    /** Rows of air between the lowest part and a feedback wire running below. */
    private static final int FEEDBACK_DROP = 2;

    private final LayoutDrawing drawing;
    private final ColumnsAndRows placement;

    SimplePaths(LayoutDrawing drawing, ColumnsAndRows placement) {
        this.drawing = drawing;
        this.placement = placement;
    }

    /** Whether a wire from {@code driver} to the pin at {@code point} goes back to it, under the parts. */
    static boolean goesBack(GridPoint point, GridPoint driver) {
        return point.x() <= driver.x();
    }

    /** A simple way from {@code point} to its net: below the parts when it goes back, else a straight or Z one. */
    Optional<List<GridPoint>> pathFor(GridPoint point, GridPoint driver, int net) {
        return goesBack(point, driver)
                ? feedbackTap(point, net).or(() -> feedbackPath(point, driver, net))
                : directPath(point, driver, net);
    }

    /**
     * A wire from a pin right of its driver: a straight line when they share a row, else left along the pin's
     * row, up or down in a free column (the nearest to the pin first) and left along the driver's row. It stops
     * at the first point of its net it meets, so a signal feeding several parts is one trunk with taps.
     */
    private Optional<List<GridPoint>> directPath(GridPoint consumer, GridPoint driver, int net) {
        if (consumer.y() == driver.y()) {
            return freeUpToTheNet(List.of(consumer, driver), net);
        }
        int stop = firstStopOnThePinsRow(consumer, driver, net);
        RowPassage driverRow = new RowPassage(driver.y(), driver.x(), consumer.x(), net);
        for (int x = consumer.x() - 1; x > stop; x--) {
            Optional<List<GridPoint>> path = turningAt(consumer, x, driver, net, driverRow);
            if (path.isPresent()) {
                return path;
            }
        }
        if (stop > driver.x()) {
            return freeUpToTheNet(List.of(consumer, new GridPoint(stop, consumer.y()),
                    new GridPoint(stop, driver.y()), driver), net);
        }
        return Optional.empty();
    }

    /**
     * The column of the first point, left along the pin's row, where {@link #directPath} stops looking: a point
     * of the net (every wire turning farther left is cut there, the same wire as turning there) or one the wire
     * may not run along (every wire turning farther left runs over it); the driver's column when there is none.
     * Trying each column across a 32-bit design in gates, each wire walked whole, was most of a long import once
     * the router was quick.
     */
    private int firstStopOnThePinsRow(GridPoint consumer, GridPoint driver, int net) {
        for (int x = consumer.x() - 1; x > driver.x(); x--) {
            GridPoint point = new GridPoint(x, consumer.y());
            if (drawing.joins(point, net) || !drawing.occupancy().admitsPassage(point, net, true)) {
                return x;
            }
        }
        return driver.x();
    }

    /**
     * {@link #freeUpToTheNet} of the Z-shaped wire turning in column {@code x}, for a column right of where the
     * pin's row stops ({@link #firstStopOnThePinsRow}): the stretch along the pin's row is known free and without
     * a point of the net, and the stretch along the driver's row is read from {@code driverRow}, so only the
     * stretch up or down is walked.
     */
    private Optional<List<GridPoint>> turningAt(GridPoint consumer, int x, GridPoint driver, int net,
                                                 RowPassage driverRow) {
        GridPoint turn = new GridPoint(x, consumer.y());
        GridPoint corner = new GridPoint(x, driver.y());
        List<GridPoint> across = GridOccupancy.pointsOf(turn, corner);
        for (GridPoint point : across.subList(1, across.size())) {
            if (drawing.joins(point, net)) {
                return drawing.isFree(List.of(turn, point), net, Set.of(point))
                        ? Optional.of(List.of(consumer, turn, point)) : Optional.empty();
            }
        }
        OptionalInt joint = driverRow.lastJoinLeftOf(x);
        if (joint.isEmpty() || !driverRow.isClearBetween(joint.getAsInt(), x)
                || !drawing.isFree(List.of(turn, corner), net, Set.of())) {
            return Optional.empty();
        }
        return Optional.of(List.of(consumer, turn, corner, new GridPoint(joint.getAsInt(), driver.y())));
    }

    /**
     * One row between two columns as a wire of a net sees it, read once: where the wire would join its net, and
     * how many of the points it may not run along lie left of each column.
     */
    private final class RowPassage {
        private final int firstColumn;
        /** For each column, the nearest column left of it where the wire joins its net, or -1 for none. */
        private final int[] lastJoin;
        /** For each column, how many columns left of it, from the first, the wire may not run along. */
        private final int[] blockedBefore;

        RowPassage(int row, int firstColumn, int lastColumn, int net) {
            this.firstColumn = firstColumn;
            int count = lastColumn - firstColumn + 1;
            lastJoin = new int[count + 1];
            blockedBefore = new int[count + 1];
            int join = -1;
            for (int index = 0; index < count; index++) {
                lastJoin[index] = join;
                GridPoint point = new GridPoint(firstColumn + index, row);
                blockedBefore[index + 1] = blockedBefore[index]
                        + (drawing.occupancy().admitsPassage(point, net, true) ? 0 : 1);
                if (drawing.joins(point, net)) {
                    join = index;
                }
            }
            lastJoin[count] = join;
        }

        /** The nearest column left of {@code column} where the wire joins its net. */
        OptionalInt lastJoinLeftOf(int column) {
            int join = lastJoin[column - firstColumn];
            return join < 0 ? OptionalInt.empty() : OptionalInt.of(firstColumn + join);
        }

        /** Whether the wire may run along every point strictly between columns {@code from} and {@code to}. */
        boolean isClearBetween(int from, int to) {
            return blockedBefore[to - firstColumn] - blockedBefore[from + 1 - firstColumn] == 0;
        }
    }

    /** {@code corners} cut at the first point already joined to {@code net}, when that wire may be drawn. */
    private Optional<List<GridPoint>> freeUpToTheNet(List<GridPoint> corners, int net) {
        List<GridPoint> cut = new ArrayList<>();
        cut.add(corners.getFirst());
        for (int index = 1; index < corners.size(); index++) {
            List<GridPoint> points = GridOccupancy.pointsOf(corners.get(index - 1), corners.get(index));
            for (GridPoint point : points.subList(1, points.size())) {
                if (drawing.joins(point, net)) {
                    cut.add(point);
                    return drawing.isFree(cut, net) ? Optional.of(cut) : Optional.empty();
                }
            }
            cut.add(corners.get(index));
        }
        return Optional.empty();
    }

    /**
     * A wire from a pin left of its driver back to it, under the parts and under the wires already drawn there
     * (so it does not run tight along a clock or a reset): right out of the driver, down, left, up to the pin's
     * row and right into the pin. Tried with the first free columns next to each pin and the first free row
     * below; empty when the pins are not on the sides that allows or no such way is free.
     */
    private Optional<List<GridPoint>> feedbackPath(GridPoint consumer, GridPoint driver, int net) {
        int bottom = lowestRow(consumer.x(), driver.x()) + FEEDBACK_DROP;
        WayDown consumerSide = new WayDown(consumer, -1, bottom + TUNNEL_SEARCH, net);
        WayDown driverSide = new WayDown(driver, 1, bottom + TUNNEL_SEARCH, net);
        for (int drop = 0; drop <= TUNNEL_SEARCH; drop++) {
            int row = bottom + drop;
            RowPassage under = null; // read only when both sides fit somewhere on this row
            for (int out = 1; out <= TUNNEL_SEARCH; out++) {
                if (!driverSide.isFree(out, row)) {
                    continue;
                }
                for (int in = 1; in <= TUNNEL_SEARCH; in++) {
                    if (!consumerSide.isFree(in, row)) {
                        continue;
                    }
                    if (under == null) {
                        under = new RowPassage(row, consumer.x() - TUNNEL_SEARCH, driver.x() + TUNNEL_SEARCH,
                                net);
                    }
                    // The two sides were checked; the stretch under the parts is the rest of the wire.
                    if (under.isClearBetween(consumer.x() - in, driver.x() + out)) {
                        return Optional.of(List.of(consumer, consumer.translate(-in, 0),
                                new GridPoint(consumer.x() - in, row), new GridPoint(driver.x() + out, row),
                                driver.translate(out, 0), driver));
                    }
                }
            }
        }
        return Optional.empty();
    }

    /**
     * A short wire from a pin behind its driver down to its net's wires below it, mostly the loop an earlier pin
     * of the signal already runs under the parts: left out of the pin, then straight down to the first point of
     * the net, tried with the first free columns next to the pin. Empty when nothing of the net lies below.
     */
    private Optional<List<GridPoint>> feedbackTap(GridPoint consumer, int net) {
        int lowest = drawing.netBox(net).maximumY();
        if (lowest <= consumer.y()) {
            return Optional.empty();
        }
        for (int in = 1; in <= TUNNEL_SEARCH; in++) {
            GridPoint turn = consumer.translate(-in, 0);
            Optional<List<GridPoint>> tap = freeUpToTheNet(List.of(consumer, turn,
                    new GridPoint(turn.x(), lowest)), net);
            if (tap.isPresent()) {
                return tap;
            }
        }
        return Optional.empty();
    }

    /**
     * The side of a {@link #feedbackPath} at one of its pins, read once: out from the pin along its row for a
     * few units, then down to a row under the parts. Asked for every row and every number of units, as the
     * whole stretch walked each time, it was most of the time of a 32-bit design's feedback wires.
     */
    private final class WayDown {
        private final GridPoint pin;
        private final int step;
        private final int net;
        /** For each number of units out: the stretch along the pin's row is free and the wire may turn there. */
        private final boolean[] turns;
        /** For each number of units out: the first row below the pin's the wire may not run down through. */
        private final int[] firstBlockedRow;

        WayDown(GridPoint pin, int step, int lowestRow, int net) {
            this.pin = pin;
            this.step = step;
            this.net = net;
            turns = new boolean[TUNNEL_SEARCH + 1];
            firstBlockedRow = new int[TUNNEL_SEARCH + 1];
            GridOccupancy occupancy = drawing.occupancy();
            boolean alongFree = true;
            for (int units = 1; units <= TUNNEL_SEARCH; units++) {
                GridPoint turn = pin.translate(step * units, 0);
                if (units > 1) {
                    alongFree &= occupancy.admitsPassage(pin.translate(step * (units - 1), 0), net, true);
                }
                turns[units] = alongFree && drawing.admitsAnEnd(turn, net);
                firstBlockedRow[units] = Integer.MAX_VALUE;
                for (int row = pin.y() + 1; row < lowestRow; row++) {
                    if (!occupancy.admitsPassage(new GridPoint(turn.x(), row), net, false)) {
                        firstBlockedRow[units] = row;
                        break;
                    }
                }
            }
        }

        /** Whether the side {@code units} out and down to {@code row} may be drawn (as {@code isFree} rules). */
        boolean isFree(int units, int row) {
            GridPoint turn = pin.translate(step * units, 0);
            if (row <= pin.y()) {
                return drawing.isFree(List.of(new GridPoint(turn.x(), row), turn, pin), net, Set.of(pin));
            }
            return turns[units] && row <= firstBlockedRow[units]
                    && drawing.admitsAnEnd(new GridPoint(turn.x(), row), net);
        }
    }

    /** The lowest row a part, or a wire, reaches between columns {@code fromX} and {@code toX}. */
    private int lowestRow(int fromX, int toX) {
        return Math.max(placement.lowestPartRow(fromX, toX), drawing.lowestWireRow(fromX, toX));
    }
}
