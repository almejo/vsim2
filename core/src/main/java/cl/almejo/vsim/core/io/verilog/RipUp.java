package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.placement.GridOccupancy;
import cl.almejo.vsim.core.io.placement.WireRouter;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * Making way through other wires when no way is free: a wire (or a tunnel) may take the place of a few other nets'
 * wires, which are taken back and routed again. Bounded so it always ends: few nets at a time, few times each, and
 * not deeper than a net routed again taking back others.
 */
final class RipUp {

    /**
     * Extra cost of each place a wire takes from another net's wire when no way is free: high, so it goes through
     * as few as it can (those wires are then taken back and routed again).
     */
    private static final int RIP_COST = 12;
    /** The most nets one wire, or one tunnel, may take back to make its way. */
    private static final int MOST_RIPPED = 3;
    /** How many times a net may be taken back and routed again. */
    private static final int MOST_RIPS_PER_NET = 2;
    /** How deep routing again may go: a net routed again may take back others, those no more. */
    private static final int MOST_RIP_DEPTH = 2;

    private final LayoutDrawing drawing;
    private final IntPredicate tunnelled;
    private final IntConsumer routeAgain;
    /** The nets being routed right now (never taken back while they are). */
    private final Set<Integer> busy = new LinkedHashSet<>();
    /** How many times each net was taken back. */
    private final Map<Integer, Integer> rips = new HashMap<>();
    /** What a wire may go through when no way is free: wires of nets that may be taken back. */
    private final WireRouter.Passage loose = new WireRouter.Passage() {
        @Override
        public int cost(GridPoint point, int net, boolean horizontal) {
            GridOccupancy occupancy = drawing.occupancy();
            if (occupancy.admitsPassage(point, net, horizontal)) {
                return 0;
            }
            if (drawing.isFixedForAnother(point, net)) {
                return WireRouter.BLOCKED;
            }
            return occupancy.admitsPassageIgnoring(point, net, horizontal, RipUp.this::mayRip) ? RIP_COST
                    : WireRouter.BLOCKED;
        }

        @Override
        public boolean isCrossing(GridPoint point, int net) {
            return drawing.occupancy().isCrossingIgnoring(point, net, RipUp.this::mayRip);
        }
    };

    /**
     * Rip-up on {@code drawing}; a net {@code tunnelled} accepts is never taken back (its tunnel is placed), and a
     * net taken back is drawn again by {@code routeAgain}.
     */
    RipUp(LayoutDrawing drawing, IntPredicate tunnelled, IntConsumer routeAgain) {
        this.drawing = drawing;
        this.tunnelled = tunnelled;
        this.routeAgain = routeAgain;
    }

    /** {@code net} is being routed: it is not taken back until {@link #stopRouting}. */
    void startRouting(int net) {
        busy.add(net);
    }

    void stopRouting(int net) {
        busy.remove(net);
    }

    /** Whether the net being routed may still take others back (it is not too deep among nets routed again). */
    boolean mayGoDeeper() {
        return busy.size() <= MOST_RIP_DEPTH;
    }

    /** What a wire may go through when no way is free: the grid's rules, but nets that may be taken back. */
    WireRouter.Passage passage() {
        return loose;
    }

    /** Whether {@code net}'s wires may be taken back now to make way for another net. */
    boolean mayRip(int net) {
        return net >= 0 && !busy.contains(net) && !tunnelled.test(net)
                && rips.getOrDefault(net, 0) < MOST_RIPS_PER_NET && drawing.hasWires(net);
    }

    /**
     * Takes back the nets in the way of {@code corners} (and {@code alsoInTheWay}), draws ({@code draw}) and routes
     * those nets again; false, drawing nothing, when too many nets are in the way or one may not be taken back.
     */
    boolean drawTakingBack(List<GridPoint> corners, int net, Set<Integer> alsoInTheWay, Runnable draw) {
        Optional<Set<Integer>> inTheWay = netsInTheWay(corners, net);
        if (inTheWay.isEmpty()) {
            return false;
        }
        Set<Integer> ripped = new LinkedHashSet<>(inTheWay.get());
        ripped.addAll(alsoInTheWay);
        if (ripped.size() > MOST_RIPPED || !ripped.stream().allMatch(this::mayRip)) {
            return false;
        }
        ripped.forEach(this::takeBack);
        if (!drawing.isFree(corners, net)) {
            ripped.forEach(routeAgain::accept);
            return false;
        }
        draw.run();
        ripped.forEach(routeAgain::accept);
        return true;
    }

    /** The nets whose wires lie in {@code box}; empty when a part, a pin or a net that stays lies there. */
    Optional<Set<Integer>> netsOn(Bounds box) {
        Set<Integer> nets = new LinkedHashSet<>();
        for (int x = box.x(); x <= box.maximumX(); x++) {
            for (int y = box.y(); y <= box.maximumY(); y++) {
                GridPoint point = new GridPoint(x, y);
                Set<Integer> here = drawing.occupancy().netsAt(point);
                if (drawing.isFixed(point) || !here.stream().allMatch(this::mayRip)) {
                    return Optional.empty();
                }
                nets.addAll(here);
            }
        }
        return Optional.of(nets);
    }

    /**
     * The nets whose wires stand where {@code corners} would go for {@code net}; empty when something that is not
     * a wire (a part, a pin) is in the way.
     */
    private Optional<Set<Integer>> netsInTheWay(List<GridPoint> corners, int net) {
        GridOccupancy occupancy = drawing.occupancy();
        Set<Integer> inTheWay = new LinkedHashSet<>();
        for (int index = 1; index < corners.size(); index++) {
            GridPoint from = corners.get(index - 1);
            GridPoint to = corners.get(index);
            boolean horizontal = from.y() == to.y();
            for (GridPoint point : GridOccupancy.pointsOf(from, to)) {
                boolean own = point.equals(corners.getFirst()) || point.equals(corners.getLast());
                boolean end = point.equals(from) || point.equals(to);
                boolean free = own || (end ? occupancy.admitsPoint(point, net)
                        : occupancy.admitsPassage(point, net, horizontal));
                if (!free) {
                    Set<Integer> here = occupancy.netsAt(point);
                    here.remove(net);
                    if (here.isEmpty() || !here.stream().allMatch(this::mayRip)) {
                        return Optional.empty();
                    }
                    inTheWay.addAll(here);
                }
            }
        }
        return Optional.of(inTheWay);
    }

    /** Takes {@code net}'s wires off the drawing, keeping its pins, to route it again. */
    private void takeBack(int net) {
        rips.merge(net, 1, Integer::sum);
        drawing.eraseWiresOf(net);
    }
}
