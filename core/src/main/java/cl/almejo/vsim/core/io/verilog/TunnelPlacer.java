package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.placement.GridOccupancy;
import cl.almejo.vsim.core.tunnel.TunnelKind;
import cl.almejo.vsim.core.tunnel.Tunnels;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static cl.almejo.vsim.core.io.verilog.GridDistances.distance;
import static cl.almejo.vsim.core.io.verilog.GridDistances.grown;

/**
 * The tunnels of a Verilog layout, for the consumers of a signal left without a wire: an entrance near the driver
 * and an exit near each consumer, each joined to its pin by a short wire, in a free spot with air around it (so it
 * never closes another pin's way); named after the Verilog signal and noted, as information.
 */
final class TunnelPlacer {

    /** How far from its pin a tunnel's tag is looked for, in units. */
    static final int TUNNEL_SEARCH = 12;
    /** How far from its pin a tunnel taking back other wires is looked for. */
    private static final int RIP_TUNNEL_SEARCH = 4;
    /** Units between the points of a net's wires an entrance may hang from, and how many of them are tried. */
    private static final int ANCHOR_SPACING = 4;
    private static final int MOST_ANCHORS = 16;
    /** How far the short wire of a tunnel taking back other wires may go around its two pins. */
    private static final int RIP_TUNNEL_MARGIN = 2;

    /** One try for a tunnel's place: how far its short wire may go around its two pins, and the units of air. */
    private record TunnelRound(int margin, int air) {
    }

    /**
     * The tries for a tunnel's place: with a unit of air around the tunnel and a short wire first; then a longer
     * wire; then, where the wires are dense, without the air.
     */
    private static final List<TunnelRound> TUNNEL_ROUNDS = List.of(new TunnelRound(2, 1), new TunnelRound(6, 1),
            new TunnelRound(6, 0));

    /** The tunnel to place: an entrance or an exit, its type and its parameters (its name, an entrance's colour). */
    private record Tag(TunnelKind kind, ComponentType type, Map<String, Object> parameters) {
        /** Whether the tunnel's pin joins the net once drawn: an entrance leads the net out from there. */
        boolean joinsTheNet() {
            return kind == TunnelKind.ENTRANCE;
        }
    }

    /** Where a tunnel could go: its position and rotation, where its pin lands, and how far that is. */
    private record Spot(GridPoint position, Rotation rotation, GridPoint pin, int distance) {
    }

    private final LayoutDrawing drawing;
    private final RipUp ripUp;
    private final ColumnsAndRows placement;
    private final VerilogNames names;
    private final String module;
    private final TunnelNaming naming;
    private final List<ImportNote> notes = new ArrayList<>();
    private final Set<String> tunnelNames = new LinkedHashSet<>();
    /** The nets one of whose tunnels found no free place and lies over other things (the layout tries again). */
    private final Set<Integer> squeezed = new LinkedHashSet<>();

    /** Tunnels on {@code drawing}, for {@code module}'s signals as {@code placement} placed their parts. */
    TunnelPlacer(LayoutDrawing drawing, RipUp ripUp, ColumnsAndRows placement, VerilogNames names, String module) {
        this.drawing = drawing;
        this.ripUp = ripUp;
        this.placement = placement;
        this.names = names;
        this.module = module;
        this.naming = new TunnelNaming(placement.signals(), names::nameOf);
    }

    /** One information note for each tunnel name used. */
    List<ImportNote> notes() {
        return notes;
    }

    Set<String> tunnelNames() {
        return tunnelNames;
    }

    /** The nets one of whose tunnels found no free place, so lies over other things. */
    Set<Integer> squeezed() {
        return squeezed;
    }

    /**
     * The signal's {@code consumers} joined by a tunnel named after it: one entrance near the driver, one exit near
     * each consumer, each with a short wire.
     */
    void tunnel(int net, BusGlue.Signal signal, List<BusGlue.Endpoint> consumers) {
        String name = tunnelName(signal);
        int color = Tunnels.freeColor(drawing.document());
        placeTunnel(tag(TunnelKind.ENTRANCE, VerilogPart.inOrder(Map.entry(Tunnels.NAME, name),
                Map.entry(Tunnels.COLOR, color))),
                placement.pinPoint(signal.driver()), net);
        for (BusGlue.Endpoint consumer : consumers) {
            placeTunnel(tag(TunnelKind.EXIT, Map.of(Tunnels.NAME, name)), placement.pinPoint(consumer), net);
        }
        if (tunnelNames.add(name)) {
            notes.add(ImportNote.about(ImportNote.Kind.INFORMATION, module, VerilogNotes.TUNNEL, name));
        }
    }

    private Tag tag(TunnelKind kind, Map<String, Object> parameters) {
        String typeId = kind.typeId();
        return new Tag(kind, drawing.registry().require(typeId), parameters);
    }

    /**
     * A tunnel whose pin is joined by a short wire to {@code pin}: the nearest free spot (horizontal, so its name
     * reads; with a unit of air around it, so it never closes another pin's way) from which the router finds a
     * way. With none (a pin walled in by other wires, seen only in big gate-level modules): an entrance hangs from
     * any point of its net's wires; failing that, the tunnel takes the place of a few other nets' wires, which
     * are routed again. Only when even that fails does the tunnel's pin go on {@code pin} itself, over wires; the
     * net is then {@linkplain #squeezed() noted} and the whole layout tried again with it routed first.
     */
    private void placeTunnel(Tag tag, GridPoint pin, int net) {
        List<Spot> spots = spotsAround(tag, pin);
        for (TunnelRound round : TUNNEL_ROUNDS) {
            for (Spot spot : spots) {
                if (spot.distance() > 0 && joinedTunnel(tag, spot, pin, net, round)) {
                    return;
                }
            }
        }
        if (tag.joinsTheNet() && entranceOnTheWires(tag, pin, net)) {
            return;
        }
        for (Spot spot : spots) {
            if (spot.distance() > 0 && spot.distance() <= RIP_TUNNEL_SEARCH && tunnelTakingBack(tag, spot, pin, net)) {
                return;
            }
        }
        squeezed.add(net);
        addTunnel(tag, spots.getFirst(), net);
    }

    /**
     * An entrance by any point of its net's wires when there is no room by the driver: the net already reaches
     * other parts, and the entrance may hang from it anywhere (the points nearest the driver first, a few units
     * apart, never where another net's wire crosses).
     */
    private boolean entranceOnTheWires(Tag tag, GridPoint driver, int net) {
        List<GridPoint> anchors = new ArrayList<>();
        for (Wire wire : drawing.wiresOf(net)) {
            for (GridPoint point : GridOccupancy.pointsOf(wire.start(), wire.end())) {
                if (drawing.occupancy().admitsPoint(point, net) && !drawing.isPartPoint(point)
                        && anchors.stream().noneMatch(other -> distance(other, point) < ANCHOR_SPACING)) {
                    anchors.add(point);
                }
            }
        }
        anchors.sort(Comparator.comparingInt(point -> distance(point, driver)));
        for (GridPoint anchor : anchors.subList(0, Math.min(MOST_ANCHORS, anchors.size()))) {
            for (Spot spot : spotsAround(tag, anchor)) {
                if (spot.distance() > 0 && spot.distance() <= RIP_TUNNEL_SEARCH
                        && joinedTunnel(tag, spot, anchor, net, TUNNEL_ROUNDS.getFirst())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * A tunnel at {@code spot} joined to {@code pin} by a short wire, taking back the few nets whose wires stand
     * on its place or its way (they are routed again after); false when anything else is in the way.
     */
    private boolean tunnelTakingBack(Tag tag, Spot spot, GridPoint pin, int net) {
        Bounds box = boxOf(tag, spot);
        Optional<Set<Integer>> onThePlace = ripUp.netsOn(box);
        if (onThePlace.isEmpty()) {
            return false;
        }
        Optional<List<GridPoint>> path = drawing.router().route(pin, net, spot.pin()::equals,
                grown(pin, spot.pin(), RIP_TUNNEL_MARGIN), point -> distance(point, spot.pin()), ripUp.passage());
        if (path.isEmpty() || !staysOutOf(path.get(), box, spot.pin())) {
            return false;
        }
        return ripUp.drawTakingBack(path.get(), net, onThePlace.get(), () -> drawTunnel(tag, spot, path.get(), net));
    }

    /** A tunnel at {@code spot} and its short wire {@code path}; the tunnel's pin joins the net when it leads out. */
    private void drawTunnel(Tag tag, Spot spot, List<GridPoint> path, int net) {
        addTunnel(tag, spot, net);
        drawing.addPath(path, net);
        if (tag.joinsTheNet()) {
            drawing.anchor(spot.pin(), net);
        }
    }

    /**
     * Whether a tunnel fits at {@code spot} with {@code round}'s air around it and a short wire (within its margin
     * of the two pins) from {@code pin}; if so, both are drawn.
     */
    private boolean joinedTunnel(Tag tag, Spot spot, GridPoint pin, int net, TunnelRound round) {
        Bounds box = boxOf(tag, spot);
        if (!isEmpty(box, round.air())) {
            return false;
        }
        Optional<List<GridPoint>> path = drawing.router().route(pin, net, spot.pin()::equals,
                grown(pin, spot.pin(), round.margin()), point -> distance(point, spot.pin()));
        if (path.isEmpty() || !staysOutOf(path.get(), box, spot.pin())) {
            return false;
        }
        drawTunnel(tag, spot, path.get(), net);
        return true;
    }

    /** Every spot for a tunnel's pin within {@value #TUNNEL_SEARCH} units of {@code pin}, the nearest first. */
    private List<Spot> spotsAround(Tag tag, GridPoint pin) {
        List<Spot> spots = new ArrayList<>();
        for (Rotation rotation : List.of(Rotation.R0, Rotation.R180)) {
            Component sample = tag.type().newComponent(new ElementId("sample"), GridPoint.ORIGIN, rotation,
                    tag.parameters(), "");
            GridPoint offset = drawing.registry().typeOf(sample).pinLocation(sample, 0);
            for (int deltaX = -TUNNEL_SEARCH; deltaX <= TUNNEL_SEARCH; deltaX++) {
                for (int deltaY = -TUNNEL_SEARCH; deltaY <= TUNNEL_SEARCH; deltaY++) {
                    GridPoint tunnelPin = pin.translate(deltaX, deltaY);
                    spots.add(new Spot(tunnelPin.translate(-offset.x(), -offset.y()), rotation, tunnelPin,
                            Math.abs(deltaX) + Math.abs(deltaY)));
                }
            }
        }
        spots.sort(Comparator.comparingInt(Spot::distance));
        return spots;
    }

    private Bounds boxOf(Tag tag, Spot spot) {
        Component tunnel = tag.type().newComponent(new ElementId("sample"), spot.position(), spot.rotation(),
                tag.parameters(), "");
        return drawing.registry().typeOf(tunnel).bounds(tunnel);
    }

    private void addTunnel(Tag tag, Spot spot, int net) {
        Component tunnel = tag.type().newComponent(drawing.document().newComponentId(), spot.position(),
                spot.rotation(), tag.parameters(), "");
        drawing.document().add(tunnel);
        Bounds box = drawing.registry().typeOf(tunnel).bounds(tunnel);
        int body = drawing.newBodyNet();
        for (int x = box.x(); x <= box.maximumX(); x++) {
            for (int y = box.y(); y <= box.maximumY(); y++) {
                GridPoint point = new GridPoint(x, y);
                if (!point.equals(spot.pin())) {
                    drawing.occupancy().addPoint(point, body);
                }
            }
        }
        drawing.occupancy().addPoint(spot.pin(), net);
        drawing.addPartPoint(spot.pin());
        drawing.fix(spot.pin(), net);
    }

    /** Whether a wire along {@code corners} keeps out of {@code box} but for its {@code pin}. */
    private static boolean staysOutOf(List<GridPoint> corners, Bounds box, GridPoint pin) {
        for (int index = 1; index < corners.size(); index++) {
            for (GridPoint point : GridOccupancy.pointsOf(corners.get(index - 1), corners.get(index))) {
                if (box.contains(point) && !point.equals(pin)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Whether {@code box} and {@code air} units around it hold nothing drawn (no net's point, no wire). */
    private boolean isEmpty(Bounds box, int air) {
        int probe = drawing.unusedNet();
        for (int x = box.x() - air; x <= box.maximumX() + air; x++) {
            for (int y = box.y() - air; y <= box.maximumY() + air; y++) {
                if (!drawing.occupancy().admitsPoint(new GridPoint(x, y), probe)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * The signal's Verilog name; with none (a gate-level net Yosys did not name), {@code y[3]·1} after the nearest
     * signal that has one ({@link TunnelNaming}); a made-up one from its driver only when none is near. Never a
     * Verilog name, never one already taken by another tunnel.
     */
    private String tunnelName(BusGlue.Signal signal) {
        String name = names.nameOf(signal.bits());
        if (!name.isEmpty()) {
            return name;
        }
        Optional<String> near = naming.nearestPublicName(signal);
        String base = near.orElseGet(() -> placement.nodes().get(signal.driver().part()).part()
                .map(VerilogPart::typeId).orElse("signal").replace('-', '_'));
        String separator = near.isPresent() ? "·" : "_";
        int number = 1;
        while (names.isVerilogName(base + separator + number) || tunnelNames.contains(base + separator + number)) {
            number++;
        }
        return base + separator + number;
    }
}
