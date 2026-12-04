package cl.almejo.vsim.core.io.placement;

import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;

/**
 * What the layout has put on VSim's grid so far, by net, with VSim's connection rules ({@code NetlistCompiler}): a
 * pin or a wire end («point of interest») joins every wire that passes over it, while two wires crossing without an
 * end there do not join. So a new pin or wire end must not land on another net's point or wire, and a new wire must
 * not pass over another net's point nor run along another net's wire; it may only cross one at a right angle. It
 * also knows which points are already joined to the rest of their net ({@link #anchor}), the only places a new wire
 * may end.
 */
public final class GridOccupancy {

    /** Which way a wire covers a point. */
    private static final int HORIZONTAL = 1;
    private static final int VERTICAL = 2;
    /** No net is left out of a check. */
    private static final IntPredicate NONE = net -> false;

    private final Map<GridPoint, Set<Integer>> pointNets = new HashMap<>();
    /** For each point under a wire: net → the ways its wires cover it ({@link #HORIZONTAL} | {@link #VERTICAL}). */
    private final Map<GridPoint, Map<Integer, Integer>> coverage = new HashMap<>();
    private final Map<GridPoint, Set<Integer>> anchored = new HashMap<>();
    private int minimumX = Integer.MAX_VALUE;
    private int minimumY = Integer.MAX_VALUE;
    private int maximumX = Integer.MIN_VALUE;
    private int maximumY = Integer.MIN_VALUE;

    /** A pin or a wire end of {@code net} at {@code point}. */
    public void addPoint(GridPoint point, int net) {
        pointNets.computeIfAbsent(point, key -> new HashSet<>()).add(net);
        grow(point);
    }

    /** A straight wire of {@code net}; its ends become points of interest. */
    void addWire(GridPoint from, GridPoint to, int net) {
        int way = from.y() == to.y() ? HORIZONTAL : VERTICAL;
        for (GridPoint point : pointsOf(from, to)) {
            coverage.computeIfAbsent(point, key -> new HashMap<>()).merge(net, way, (first, second) -> first | second);
        }
        addPoint(from, net);
        addPoint(to, net);
    }

    /**
     * Marks {@code point} as joined to the rest of {@code net}: Logisim's own wires and ends are, and so is every pin
     * and added wire once joined to them. A pin placed but not yet joined is of its net without being anchored.
     */
    public void anchor(GridPoint point, int net) {
        anchored.computeIfAbsent(point, key -> new HashSet<>()).add(net);
    }

    /** Every point of a straight wire, anchored to {@code net}. */
    void anchorWire(GridPoint from, GridPoint to, int net) {
        pointsOf(from, to).forEach(point -> anchor(point, net));
    }

    /** A straight wire of {@code net} already joined to the rest of it: {@link #addWire} and {@link #anchorWire}. */
    public void addAnchoredWire(GridPoint from, GridPoint to, int net) {
        addWire(from, to, net);
        anchorWire(from, to, net);
    }

    /** Whether {@code point} is joined to the rest of {@code net} ({@link #anchor}). */
    public boolean isAnchored(GridPoint point, int net) {
        return anchored.getOrDefault(point, Set.of()).contains(net);
    }

    /** Whether a pin or a wire end of {@code net} may go at {@code point} without touching another net. */
    public boolean admitsPoint(GridPoint point, int net) {
        return admitsPointIgnoring(point, net, NONE);
    }

    /** {@link #admitsPoint} as if the nets {@code ignored} accepts were not drawn. */
    public boolean admitsPointIgnoring(GridPoint point, int net, IntPredicate ignored) {
        return !hasOther(pointNets.get(point), net, ignored) && !isCrossingIgnoring(point, net, ignored);
    }

    /** Whether a wire of {@code net} going {@code horizontal}ly may pass over {@code point}. */
    public boolean admitsPassage(GridPoint point, int net, boolean horizontal) {
        return admitsPassageIgnoring(point, net, horizontal, NONE);
    }

    /** {@link #admitsPassage} as if the nets {@code ignored} accepts were not drawn. */
    public boolean admitsPassageIgnoring(GridPoint point, int net, boolean horizontal, IntPredicate ignored) {
        if (hasOther(pointNets.get(point), net, ignored)) {
            return false;
        }
        int sameWay = horizontal ? HORIZONTAL : VERTICAL;
        Map<Integer, Integer> ways = coverage.get(point);
        if (ways == null) {
            return true;
        }
        // Loops, not streams: the router asks this for every place it looks at.
        for (Map.Entry<Integer, Integer> entry : ways.entrySet()) {
            int other = entry.getKey();
            if (other != net && (entry.getValue() & sameWay) != 0 && !ignored.test(other)) {
                return false;
            }
        }
        return true;
    }

    /** Whether another net's wire passes over {@code point}. */
    public boolean isCrossing(GridPoint point, int net) {
        return isCrossingIgnoring(point, net, NONE);
    }

    /** {@link #isCrossing} as if the nets {@code ignored} accepts were not drawn. */
    public boolean isCrossingIgnoring(GridPoint point, int net, IntPredicate ignored) {
        Map<Integer, Integer> ways = coverage.get(point);
        return ways != null && hasOther(ways.keySet(), net, ignored);
    }

    /** Every net with a pin, a wire end or a wire at {@code point}. */
    public Set<Integer> netsAt(GridPoint point) {
        Set<Integer> nets = new HashSet<>(pointNets.getOrDefault(point, Set.of()));
        nets.addAll(coverage.getOrDefault(point, Map.of()).keySet());
        return nets;
    }

    /**
     * Takes {@code net} off {@code points}: its pins and wire ends there, its wires over them and its anchors (a
     * wire taken back to be routed again; the caller puts back the pins it keeps).
     */
    public void removeNet(Collection<GridPoint> points, int net) {
        for (GridPoint point : points) {
            removeFrom(pointNets, point, net);
            removeFrom(anchored, point, net);
            Map<Integer, Integer> ways = coverage.get(point);
            if (ways != null) {
                ways.remove(net);
                if (ways.isEmpty()) {
                    coverage.remove(point);
                }
            }
        }
    }

    private static void removeFrom(Map<GridPoint, Set<Integer>> byPoint, GridPoint point, int net) {
        Set<Integer> nets = byPoint.get(point);
        if (nets != null) {
            nets.remove(net);
            if (nets.isEmpty()) {
                byPoint.remove(point);
            }
        }
    }

    /** Whether {@code point} lies within the drawn area grown by {@code margin} on each side. */
    boolean isNear(GridPoint point, int margin) {
        return point.x() >= minimumX - margin && point.x() <= maximumX + margin
                && point.y() >= minimumY - margin && point.y() <= maximumY + margin;
    }

    /** The lowest row anything drawn reaches (the largest y), or 0 when nothing is drawn yet. */
    int bottom() {
        return maximumY == Integer.MIN_VALUE ? 0 : maximumY;
    }

    /** The grid points of a straight wire, both ends included. */
    public static List<GridPoint> pointsOf(GridPoint from, GridPoint to) {
        int steps = Math.abs(to.x() - from.x()) + Math.abs(to.y() - from.y());
        int stepX = Integer.signum(to.x() - from.x());
        int stepY = Integer.signum(to.y() - from.y());
        List<GridPoint> points = new ArrayList<>();
        for (int step = 0; step <= steps; step++) {
            points.add(from.translate(step * stepX, step * stepY));
        }
        return points;
    }

    /** Whether {@code nets} (null for none) holds a net other than {@code net} that {@code ignored} refuses. */
    private static boolean hasOther(Set<Integer> nets, int net, IntPredicate ignored) {
        if (nets == null) {
            return false;
        }
        for (int other : nets) {
            if (other != net && !ignored.test(other)) {
                return true;
            }
        }
        return false;
    }

    private void grow(GridPoint point) {
        minimumX = Math.min(minimumX, point.x());
        minimumY = Math.min(minimumY, point.y());
        maximumX = Math.max(maximumX, point.x());
        maximumY = Math.max(maximumY, point.y());
    }
}
