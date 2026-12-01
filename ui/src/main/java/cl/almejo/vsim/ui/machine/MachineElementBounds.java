package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Where the things of a machine's diagram are drawn, in diagram units: the circle of a state, the path of an arrow,
 * the paper of a note and the box of a free text. What «Zoom a la selección», Buscar's highlights and its travel to a
 * match frame.
 */
final class MachineElementBounds {

    private MachineElementBounds() {
    }

    /** The union of what {@code selection} holds (the things no longer in {@code machine} left out); empty if none. */
    static Optional<Rectangle2D> of(StateMachine machine, MachineSelection selection) {
        return of(machine, selection.stateIds(), selection.transitionIds(), selection.noteIds(),
                selection.textIds());
    }

    /** The union of the given states, arrows, notes and texts that are in {@code machine}; empty when none is. */
    static Optional<Rectangle2D> of(StateMachine machine, Set<String> stateIds, Set<String> transitionIds,
                                    Set<String> noteIds, Set<String> textIds) {
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine);
        List<Rectangle2D> boxes = new ArrayList<>();
        stateIds.stream().filter(stateId -> machine.state(stateId).isPresent())
                .forEach(stateId -> boxes.add(geometry.circle(stateId).getBounds2D()));
        transitionIds.stream().filter(transitionId -> machine.transition(transitionId).isPresent())
                .forEach(transitionId -> boxes.add(geometry.arrow(transitionId).path().getBounds2D()));
        machine.notes().stream().filter(note -> noteIds.contains(note.id()))
                .forEach(note -> boxes.add(MachineNotePainting.paperOf(note)));
        machine.texts().stream().filter(text -> textIds.contains(text.id()))
                .forEach(text -> boxes.add(MachineTextPainting.box(text)));
        return union(boxes.stream());
    }

    /** What {@code machine} covers: its states and arrows, its notes and its texts; empty when it has none. */
    static Optional<Rectangle2D> ofDiagram(StateMachine machine) {
        return union(Stream.of(MachineDiagramGeometry.of(machine).bounds(), MachineNotePainting.bounds(machine),
                MachineTextPainting.bounds(machine)).flatMap(Optional::stream));
    }

    /** The union of {@code boxes}; empty when there is none. */
    static Optional<Rectangle2D> union(Stream<Rectangle2D> boxes) {
        return boxes.reduce(Rectangle2D::createUnion);
    }
}
