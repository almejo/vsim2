package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.placement.GridOccupancy;
import cl.almejo.vsim.core.io.placement.WireRouter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What one try of the Verilog layout has drawn so far: the document, the grid it takes ({@link GridOccupancy}) and,
 * for each net, its wires, the box around its points and the points that are its for good (pins, the units kept
 * outside them, tunnels' pins), so a net's wires can be taken back and routed again. Signals are nets 0, 1, 2…;
 * every part's body, and every pin no signal reaches, is a negative net of its own.
 */
final class LayoutDrawing {

    private final ComponentTypeRegistry registry;
    private final CircuitDocument document = new CircuitDocument();
    private final GridOccupancy occupancy = new GridOccupancy();
    private final WireRouter router = new WireRouter(occupancy);
    /** The pins of parts and tunnels: a wire never turns or ends on one. */
    private final Set<GridPoint> partPoints = new HashSet<>();
    /** The box around the points each net has joined so far (the router heads for it). */
    private final Map<Integer, Bounds> netBoxes = new HashMap<>();
    /** The wires drawn for each net, so they can be taken back and routed again. */
    private final Map<Integer, List<Wire>> wiresOf = new HashMap<>();
    /** Each net's pins, the units kept outside them and its tunnels' pins: what taking it back leaves. */
    private final Map<Integer, List<GridPoint>> fixedOf = new HashMap<>();
    /** The net each of those points belongs to (a wire never goes through one of another net). */
    private final Map<GridPoint, Integer> fixedOwner = new HashMap<>();
    private int nextBodyNet = -1;

    LayoutDrawing(ComponentTypeRegistry registry) {
        this.registry = registry;
    }

    ComponentTypeRegistry registry() {
        return registry;
    }

    CircuitDocument document() {
        return document;
    }

    GridOccupancy occupancy() {
        return occupancy;
    }

    WireRouter router() {
        return router;
    }

    /** A net of its own, never a signal's: for a part's body, or a pin no signal reaches. */
    int newBodyNet() {
        return nextBodyNet--;
    }

    /** A net nothing drawn belongs to, to ask whether a place is empty. */
    int unusedNet() {
        return nextBodyNet - 1;
    }

    /** {@code point} is a pin of a part or a tunnel. */
    void addPartPoint(GridPoint point) {
        partPoints.add(point);
    }

    boolean isPartPoint(GridPoint point) {
        return partPoints.contains(point);
    }

    /** {@code point} is {@code net}'s for good: a pin, a unit kept outside one, a tunnel's pin. */
    void fix(GridPoint point, int net) {
        fixedOf.computeIfAbsent(net, key -> new ArrayList<>()).add(point);
        fixedOwner.put(point, net);
    }

    /** Whether {@code point} is some net's for good ({@link #fix}). */
    boolean isFixed(GridPoint point) {
        return fixedOwner.containsKey(point);
    }

    /** Whether {@code point} is for good ({@link #fix}) a net other than {@code net}. */
    boolean isFixedForAnother(GridPoint point, int net) {
        Integer owner = fixedOwner.get(point);
        return owner != null && owner != net;
    }

    /** {@code point} is joined to the rest of {@code net}: a wire of the net may end there. */
    void anchor(GridPoint point, int net) {
        occupancy.anchor(point, net);
        joinTheBox(net, point);
    }

    private void joinTheBox(int net, GridPoint point) {
        netBoxes.merge(net, new Bounds(point.x(), point.y(), 0, 0), Bounds::union);
    }

    /** The box around the points {@code net} has joined so far. */
    Bounds netBox(int net) {
        return netBoxes.get(net);
    }

    /** The wires drawn for {@code net}; none when it has none. */
    List<Wire> wiresOf(int net) {
        return wiresOf.getOrDefault(net, List.of());
    }

    boolean hasWires(int net) {
        return wiresOf.containsKey(net);
    }

    /** The wire along {@code corners}, of {@code net}, drawn and joined to the net. */
    void addPath(List<GridPoint> corners, int net) {
        for (int index = 1; index < corners.size(); index++) {
            if (corners.get(index - 1).equals(corners.get(index))) {
                continue;
            }
            Wire wire = new Wire(document.newWireId(), corners.get(index - 1), corners.get(index));
            document.add(wire);
            wiresOf.computeIfAbsent(net, key -> new ArrayList<>()).add(wire);
            occupancy.addAnchoredWire(corners.get(index - 1), corners.get(index), net);
            joinTheBox(net, corners.get(index - 1));
            joinTheBox(net, corners.get(index));
        }
    }

    /** Takes {@code net}'s wires off the drawing, keeping its pins and the points that are its for good. */
    void eraseWiresOf(int net) {
        for (Wire wire : wiresOf.remove(net)) {
            document.remove(wire.id());
            occupancy.removeNet(GridOccupancy.pointsOf(wire.start(), wire.end()), net);
        }
        for (GridPoint point : fixedOf.getOrDefault(net, List.of())) {
            occupancy.addPoint(point, net);
        }
        netBoxes.remove(net);
    }

    /** Whether a wire of {@code net} reaching {@code point} joins its net there (no other net's wire crosses). */
    boolean joins(GridPoint point, int net) {
        return occupancy.isAnchored(point, net) && !occupancy.isCrossing(point, net);
    }

    /** Whether a wire of {@code net} may end or turn at {@code point} ({@link #isFree}'s rule for corners). */
    boolean admitsAnEnd(GridPoint point, int net) {
        return occupancy.admitsPoint(point, net) && !partPoints.contains(point);
    }

    /** Whether a wire along {@code corners} may be drawn for {@code net}, from one of its pins to another. */
    boolean isFree(List<GridPoint> corners, int net) {
        return isFree(corners, net, Set.of(corners.getFirst(), corners.getLast()));
    }

    /** Whether a wire along {@code corners} may be drawn for {@code net}; {@code ownPins} are not checked. */
    boolean isFree(List<GridPoint> corners, int net, Set<GridPoint> ownPins) {
        for (int index = 1; index < corners.size(); index++) {
            GridPoint from = corners.get(index - 1);
            GridPoint to = corners.get(index);
            boolean horizontal = from.y() == to.y();
            for (GridPoint point : GridOccupancy.pointsOf(from, to)) {
                if (ownPins.contains(point)) {
                    continue;
                }
                boolean end = point.equals(from) || point.equals(to);
                if (end ? !admitsAnEnd(point, net) : !occupancy.admitsPassage(point, net, horizontal)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The lowest row a wire reaches between columns {@code fromX} and {@code toX}; 0 with none. */
    int lowestWireRow(int fromX, int toX) {
        int lowest = 0;
        for (Wire wire : document.wires()) {
            if (Math.max(wire.start().x(), wire.end().x()) >= fromX
                    && Math.min(wire.start().x(), wire.end().x()) <= toX) {
                lowest = Math.max(lowest, Math.max(wire.start().y(), wire.end().y()));
            }
        }
        return lowest;
    }
}
