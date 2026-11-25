package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.minimap.MapContent;
import cl.almejo.vsim.ui.minimap.MapItem;
import cl.almejo.vsim.ui.minimap.MapLine;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * What a machine's diagram shows, for the map and the arrows ({@link MapContent}): each state a part named by its name,
 * each transition a line between the borders of its states, each note and free text a note box. The diagram's units
 * (pixels at 100 %) become grid units dividing by {@link GridPoint#PIXELS_PER_UNIT}. The boxes are worked out again
 * only when the machine changes (an edit is a new machine; the active state and the simulation never change them), and
 * the revision grows with each such change. EDT only.
 */
final class MachineBoxes implements MapContent {

    private final Supplier<Optional<StateMachine>> machine;
    private StateMachine built;
    private long revision;
    private List<MapItem> items = List.of();
    private List<MapLine> lines = List.of();
    private Optional<Bounds> extent = Optional.empty();

    /** @param machine the machine the diagram shows now (a source's, so a test draft counts); empty for none */
    MachineBoxes(Supplier<Optional<StateMachine>> machine) {
        this.machine = Objects.requireNonNull(machine, "machine");
    }

    @Override
    public long revision() {
        refresh();
        return revision;
    }

    @Override
    public List<MapItem> items() {
        refresh();
        return items;
    }

    @Override
    public List<MapLine> lines() {
        refresh();
        return lines;
    }

    @Override
    public Optional<Bounds> extent() {
        refresh();
        return extent;
    }

    private void refresh() {
        Optional<StateMachine> now = machine.get();
        StateMachine current = now.orElse(null);
        if (current == built) {
            return;
        }
        if (current != null && current.equals(built)) {
            built = current; // an equal copy (a source gave a new instance): nothing to rebuild
            return;
        }
        built = current;
        revision++;
        if (current == null) {
            items = List.of();
            lines = List.of();
            extent = Optional.empty();
            return;
        }
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(current);
        List<MapItem> boxes = new ArrayList<>();
        for (MachineState state : current.states()) {
            boxes.add(new MapItem(MapItem.Kind.PART, gridBounds(geometry.circle(state.id()).getBounds2D()),
                    state.name()));
        }
        for (MachineNote note : current.notes()) {
            boxes.add(new MapItem(MapItem.Kind.NOTE, gridBounds(MachineNotePainting.paperOf(note)), ""));
        }
        for (MachineText text : current.texts()) {
            boxes.add(new MapItem(MapItem.Kind.NOTE, gridBounds(MachineTextPainting.box(text)), ""));
        }
        List<MapLine> drawn = new ArrayList<>();
        for (MachineTransition transition : current.transitions()) {
            MachineDiagramGeometry.Arrow arrow = geometry.arrow(transition.id());
            drawn.add(new MapLine(gridPoint(arrow.start().getX(), arrow.start().getY()),
                    gridPoint(arrow.end().getX(), arrow.end().getY())));
        }
        items = List.copyOf(boxes);
        lines = List.copyOf(drawn);
        extent = geometry.bounds().map(MachineBoxes::gridBounds).map(diagram -> union(diagram, boxes));
    }

    /** The box around {@code diagram} and the boxes of notes and texts, which the geometry's bounds leave out. */
    private static Bounds union(Bounds diagram, List<MapItem> boxes) {
        int left = diagram.x();
        int top = diagram.y();
        int right = diagram.x() + diagram.width();
        int bottom = diagram.y() + diagram.height();
        for (MapItem box : boxes) {
            left = Math.min(left, box.bounds().x());
            top = Math.min(top, box.bounds().y());
            right = Math.max(right, box.bounds().x() + box.bounds().width());
            bottom = Math.max(bottom, box.bounds().y() + box.bounds().height());
        }
        return new Bounds(left, top, right - left, bottom - top);
    }

    /** {@code diagram} (pixels at 100 %) as the smallest box of whole grid units that holds it. */
    static Bounds gridBounds(Rectangle2D diagram) {
        double unit = GridPoint.PIXELS_PER_UNIT;
        int left = (int) Math.floor(diagram.getMinX() / unit);
        int top = (int) Math.floor(diagram.getMinY() / unit);
        int right = (int) Math.ceil(diagram.getMaxX() / unit);
        int bottom = (int) Math.ceil(diagram.getMaxY() / unit);
        return new Bounds(left, top, right - left, bottom - top);
    }

    private static GridPoint gridPoint(double diagramX, double diagramY) {
        return new GridPoint((int) Math.round(diagramX / GridPoint.PIXELS_PER_UNIT),
                (int) Math.round(diagramY / GridPoint.PIXELS_PER_UNIT));
    }
}
