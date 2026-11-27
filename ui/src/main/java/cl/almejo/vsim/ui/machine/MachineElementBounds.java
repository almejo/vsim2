package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.StateMachine;

import java.awt.geom.Rectangle2D;
import java.util.Optional;
import java.util.Set;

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
        Rectangle2D result = null;
        for (String stateId : stateIds) {
            if (machine.state(stateId).isPresent()) {
                result = union(result, geometry.circle(stateId).getBounds2D());
            }
        }
        for (String transitionId : transitionIds) {
            if (machine.transition(transitionId).isPresent()) {
                result = union(result, geometry.arrow(transitionId).path().getBounds2D());
            }
        }
        for (MachineNote note : machine.notes()) {
            if (noteIds.contains(note.id())) {
                result = union(result, MachineNotePainting.paperOf(note));
            }
        }
        for (MachineText text : machine.texts()) {
            if (textIds.contains(text.id())) {
                result = union(result, MachineTextPainting.box(text));
            }
        }
        return Optional.ofNullable(result);
    }

    /** What {@code machine} covers: its states and arrows, its notes and its texts; empty when it has none. */
    static Optional<Rectangle2D> ofDiagram(StateMachine machine) {
        Optional<Rectangle2D> diagram = MachineDiagramGeometry.of(machine).bounds();
        Optional<Rectangle2D> beside = MachineNotePainting.bounds(machine).map(notes ->
                MachineTextPainting.bounds(machine).map(notes::createUnion).orElse(notes))
                .or(() -> MachineTextPainting.bounds(machine));
        return diagram.map(found -> beside.map(found::createUnion).orElse(found)).or(() -> beside);
    }

    private static Rectangle2D union(Rectangle2D sofar, Rectangle2D more) {
        return sofar == null ? more : sofar.createUnion(more);
    }
}
