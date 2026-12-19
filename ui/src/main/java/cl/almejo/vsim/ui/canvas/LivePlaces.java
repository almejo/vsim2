package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.ui.paint.PixelScreenChange;
import cl.almejo.vsim.ui.paint.WireState;

import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Where a pane shows the values of the simulation: the wires and tunnels of each net and the parts with a state, those
 * in view only, in the pane's pixels. Made once for each place of the sheet in the pane and revision of the circuit, so
 * a frame only compares values ({@link #addChangedBetween}) and never walks the circuit.
 */
final class LivePlaces {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    /** Document pixels around a wire's line: half the widest stroke of a wire. */
    private static final double WIRE_REACH = 3;
    /** Document pixels a part draws outside its box: its pins' dots, its outline and its shadow. */
    private static final double PART_REACH = UNIT;
    /** Pixels around everything, for antialiased edges and texts. */
    private static final int MARGIN = 2;

    private record NetPlaces(Optional<Net> net, List<Rectangle> places) {
    }

    private record PartPlace(Component component, ComponentType type, Rectangle place) {
    }

    private final CanvasFrame frame;
    private final CircuitRenderer renderer;
    private final Rectangle pane;
    private final Map<String, NetPlaces> nets = new HashMap<>();
    private final Map<String, PartPlace> parts = new HashMap<>();

    LivePlaces(CanvasFrame frame, CircuitRenderer renderer) {
        this.frame = frame;
        this.renderer = renderer;
        this.pane = new Rectangle(frame.size());
        RenderState state = frame.state();
        for (Wire wire : state.document().wires()) {
            state.netlist().netForWire(wire.id()).ifPresent(net -> addPlace(net, onPane(boxOf(wire))));
        }
        for (Component component : state.document().components()) {
            addPart(state, component);
        }
    }

    private void addPart(RenderState state, Component component) {
        DrawnPlaces.Part part = renderer.drawnPart(state, component);
        Rectangle place = onPane(grown(part.area(), PART_REACH));
        if (!place.intersects(pane)) {
            return;
        }
        parts.put(component.id().value(), new PartPlace(component, part.type(), place));
        if (Tunnels.isTunnel(component.typeId())) {
            state.netlist().netForPin(new PinRef(component.id(), 0)).ifPresent(net -> addPlace(net, place));
        }
    }

    private void addPlace(Net net, Rectangle place) {
        if (place.intersects(pane)) {
            nets.computeIfAbsent(net.id().value(), id -> new NetPlaces(Optional.of(net), new ArrayList<>()))
                    .places().add(place);
        }
    }

    private static Rectangle2D boxOf(Wire wire) {
        return grown(WireStrokes.line(wire).getBounds2D(), WIRE_REACH);
    }

    private static Rectangle2D grown(Rectangle2D box, double reach) {
        return new Rectangle2D.Double(box.getX() - reach, box.getY() - reach, box.getWidth() + 2 * reach,
                box.getHeight() + 2 * reach);
    }

    /** {@code box} (document pixels) in whole pixels of the pane, with room for its antialiased edges. */
    Rectangle onPane(Rectangle2D box) {
        Rectangle place = frame.documentToScreen().createTransformedShape(box).getBounds();
        place.grow(MARGIN, MARGIN);
        return place;
    }

    /** Whether these are the places of {@code other} too. */
    boolean areOf(CanvasFrame other) {
        return frame.hasTheSamePlaces(other);
    }

    /**
     * Adds to {@code pieces} everything in view that {@code now} draws differently from {@code before}, two frames of
     * these places that differ only in their values; {@code documentToDevice} is the transform of a paint.
     */
    void addChangedBetween(CanvasFrame before, CanvasFrame now, AffineTransform documentToDevice,
                           RepaintPieces pieces) {
        SimulationSnapshot old = before.state().snapshot();
        SimulationSnapshot latest = now.state().snapshot();
        long token = now.state().netlistToken();
        if (!old.netValues().equals(latest.netValues())) {
            for (NetPlaces places : nets.values()) {
                if (WireState.of(places.net(), old, token) != WireState.of(places.net(), latest, token)) {
                    places.places().forEach(pieces::add);
                }
            }
            addChangedTags(renderer.busTags(before.state(), documentToDevice),
                    renderer.busTags(now.state(), documentToDevice), pieces);
        }
        parts.forEach((id, part) -> addChangedPart(part, old.componentState(id), latest.componentState(id), pieces));
        for (ElementId memory : renderer.memoriesGoingOut(latest.time())) {
            Optional.ofNullable(parts.get(memory.value())).ifPresent(part -> pieces.add(part.place()));
        }
    }

    private void addChangedPart(PartPlace part, VisibleState before, VisibleState now, RepaintPieces pieces) {
        if (before.equals(now)) {
            return;
        }
        if (before instanceof PixelScreenState oldScreen && now instanceof PixelScreenState newScreen) {
            PixelScreenChange.between(oldScreen, newScreen, part.type(), part.component(),
                    frame.documentToScreen().getScaleX()).ifPresent(box -> pieces.add(onPane(box)));
            return;
        }
        pieces.add(part.place());
    }

    /** The tags written before or now and not the same both times. */
    private void addChangedTags(List<BusTags.Tag> before, List<BusTags.Tag> now, RepaintPieces pieces) {
        boolean sameBuses = before.size() == now.size();
        for (int index = 0; index < Math.max(before.size(), now.size()); index++) {
            if (sameBuses && before.get(index).equals(now.get(index))) {
                continue;
            }
            if (index < before.size()) {
                pieces.add(onPane(before.get(index).box()));
            }
            if (index < now.size()) {
                pieces.add(onPane(now.get(index).box()));
            }
        }
    }
}
