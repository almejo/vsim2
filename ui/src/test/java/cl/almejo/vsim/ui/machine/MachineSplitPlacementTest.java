package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.awt.geom.Area;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «⇄ Pasar a Moore» as the dialog computes it, with the states measured as the diagram draws them: a split's new state
 * covers no other state, nor its outputs line, even when the outputs make the states big or go below them.
 */
class MachineSplitPlacementTest {

    private static final List<String> LIGHTS = List.of("LUZ_ROJA", "LUZ_AMARILLA", "LUZ_VERDE", "SIRENA");

    /**
     * Rojo, Verde and Amarillo, entered with several long outputs at 1 (drawn below the circles), Rojo entered with two
     * different ones so it splits.
     */
    private static StateMachine bigOutputs() {
        List<OutputAssignment> all = LIGHTS.stream().map(name -> new OutputAssignment(name, true)).toList();
        List<MachineState> states = List.of(
                new MachineState("rojo", "Rojo", new DiagramPoint(0, 0), List.of()),
                new MachineState("verde", "Verde", new DiagramPoint(260, 0), List.of()),
                new MachineState("amarillo", "Amarillo", new DiagramPoint(130, 200), List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "rojo", "verde", "", all),
                new MachineTransition("t2", "verde", "amarillo", "x", all.subList(1, 3)),
                new MachineTransition("t3", "amarillo", "rojo", "", all.subList(0, 2)),
                new MachineTransition("t4", "verde", "rojo", "x'", all.subList(2, 4)));
        return new StateMachine(states, transitions, Optional.of("rojo"), List.of("x"), LIGHTS, false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    @Test
    void theDialogsPreviewMeasuresTheStatesAsDrawn() {
        StateMachine mealy = bigOutputs();

        StateMachine moore = Direction.TO_MOORE.preview(mealy, MachineDiagramGeometry::reachOf).result();

        Set<String> originalIds = new HashSet<>();
        mealy.states().forEach(state -> originalIds.add(state.id()));
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(moore);
        List<MachineState> copies = moore.states().stream().filter(state -> !originalIds.contains(state.id()))
                .toList();
        assertThat(copies).isNotEmpty();
        for (MachineState copy : copies) {
            for (MachineState other : moore.states()) {
                if (!other.id().equals(copy.id())) {
                    Area overlap = drawn(geometry, copy.id());
                    overlap.intersect(drawn(geometry, other.id()));
                    assertThat(overlap.isEmpty()).as("%s covers %s", copy.name(), other.name()).isTrue();
                }
            }
        }
    }

    @Test
    void aStateWhoseOutputsGoBelowItReachesPastItsCircle() {
        MachineState state = new MachineState("s", "S", new DiagramPoint(0, 0),
                LIGHTS.stream().map(name -> new OutputAssignment(name, true)).toList());

        assertThat(MachineDiagramGeometry.reachOf(state)).isGreaterThan(MachineDiagramGeometry.radiusOf(state));
        assertThat(MachineDiagramGeometry.reachOf(new MachineState("p", "P", new DiagramPoint(0, 0), List.of())))
                .isEqualTo(MachineDiagramGeometry.STATE_RADIUS);
    }

    /** The state's circle and its outputs line, as drawn. */
    private static Area drawn(MachineDiagramGeometry geometry, String stateId) {
        Area area = new Area(geometry.circle(stateId));
        geometry.outputsBounds(stateId).ifPresent(box -> area.add(new Area(box)));
        return area;
    }
}
