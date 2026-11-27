package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.minimap.MapContent;
import cl.almejo.vsim.ui.minimap.MapItem;
import cl.almejo.vsim.ui.minimap.MapLine;
import cl.almejo.vsim.ui.minimap.MapSnapshot;
import cl.almejo.vsim.ui.minimap.RebuiltMapContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * What a machine's diagram shows, for the map and the arrows ({@link MapContent}): each state a part named by its name,
 * each transition a line between the borders of its states, each note and free text a note box. The diagram's units
 * (pixels at 100 %) become grid units through {@link DiagramUnits}. The boxes are worked out again only when the
 * machine changes (an edit is a new machine; the active state and the simulation never change them), and the
 * revision grows with each such change. EDT only.
 */
final class MachineBoxes extends RebuiltMapContent {

    private final Supplier<Optional<StateMachine>> machine;
    private Optional<StateMachine> built = Optional.empty();

    /** @param machine the machine the diagram shows now (a source's, so a test draft counts); empty for none */
    MachineBoxes(Supplier<Optional<StateMachine>> machine) {
        this.machine = Objects.requireNonNull(machine, "machine");
    }

    @Override
    protected Optional<MapSnapshot> rebuiltIfChanged() {
        Optional<StateMachine> now = machine.get();
        boolean changed = !now.equals(built);
        built = now; // an equal copy (a source gave a new instance) is kept as the one seen, nothing to rebuild
        if (!changed) {
            return Optional.empty();
        }
        return Optional.of(now.map(MachineBoxes::snapshotOf).orElse(MapSnapshot.EMPTY));
    }

    private static MapSnapshot snapshotOf(StateMachine machine) {
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine);
        List<MapItem> items = itemsOf(machine, geometry);
        return new MapSnapshot(items, linesOf(machine, geometry), extentOf(geometry, items));
    }

    private static List<MapItem> itemsOf(StateMachine machine, MachineDiagramGeometry geometry) {
        List<MapItem> items = new ArrayList<>();
        machine.states().forEach(state -> items.add(new MapItem(MapItem.Kind.PART,
                DiagramUnits.toGrid(geometry.circle(state.id()).getBounds2D()), state.name())));
        machine.notes().forEach(note -> items.add(new MapItem(MapItem.Kind.NOTE,
                DiagramUnits.toGrid(MachineNotePainting.paperOf(note)), "")));
        machine.texts().forEach(text -> items.add(new MapItem(MapItem.Kind.NOTE,
                DiagramUnits.toGrid(MachineTextPainting.box(text)), "")));
        return items;
    }

    private static List<MapLine> linesOf(StateMachine machine, MachineDiagramGeometry geometry) {
        return machine.transitions().stream().map(transition -> geometry.arrow(transition.id()))
                .map(arrow -> new MapLine(DiagramUnits.toGridPoint(arrow.start().getX(), arrow.start().getY()),
                        DiagramUnits.toGridPoint(arrow.end().getX(), arrow.end().getY())))
                .toList();
    }

    /**
     * The box around the diagram's own bounds (states and arrows) and around every note and text, which the geometry
     * leaves out; a machine of notes only has no diagram bounds and still has an extent.
     */
    private static Optional<Bounds> extentOf(MachineDiagramGeometry geometry, List<MapItem> items) {
        return Stream.concat(geometry.bounds().map(DiagramUnits::toGrid).stream(), items.stream().map(MapItem::bounds))
                .reduce(Bounds::union);
    }
}
