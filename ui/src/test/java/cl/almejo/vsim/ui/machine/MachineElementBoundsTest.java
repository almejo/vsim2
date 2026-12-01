package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What «Zoom a la selección» and Buscar frame on a machine's diagram. */
class MachineElementBoundsTest {

    private final StateMachine detector = MachineFixtures.detector();
    private final MachineDiagramGeometry geometry = MachineDiagramGeometry.of(detector);

    @Test
    void twoStatesGiveTheUnionOfTheirCirclesAndGoneOnesAreLeftOut() {
        Rectangle2D expected = geometry.circle("s0").getBounds2D().createUnion(geometry.circle("s2").getBounds2D());

        assertThat(MachineElementBounds.of(detector, Set.of("s0", "s2", "gone"), Set.of(), Set.of(), Set.of()))
                .contains(expected);
        assertThat(MachineElementBounds.of(detector, Set.of("gone"), Set.of(), Set.of(), Set.of())).isEmpty();
    }

    @Test
    void theWholeDiagramIsItsStatesAndArrowsWithoutNotesOrTexts() {
        assertThat(MachineElementBounds.ofDiagram(detector)).isEqualTo(geometry.bounds());
        assertThat(MachineElementBounds.ofDiagram(StateMachine.initial().withInitialStateId(java.util.Optional.empty())
                .withStates(java.util.List.of()))).isEmpty();
    }
}
