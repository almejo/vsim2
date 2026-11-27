package cl.almejo.vsim.core.machine;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The loop side of an arrow means something only on a self loop. */
class MachineTransitionTest {

    @Test
    void anArrowBetweenTwoStatesKeepsNoLoopSide() {
        MachineTransition arrow = new MachineTransition("t", "a", "b", "x", List.of(), Optional.of(LoopSide.TOP));

        assertThat(arrow.loopSide()).isEmpty();
        assertThat(arrow.withLoopSide(Optional.of(LoopSide.LEFT)).loopSide()).isEmpty();
    }

    @Test
    void aSelfLoopKeepsItsSideAndAnEditKeepsItToo() {
        MachineTransition loop = new MachineTransition("t", "a", "a", "x", List.of(), Optional.of(LoopSide.TOP));

        assertThat(loop.loopSide()).contains(LoopSide.TOP);
        assertThat(loop.withCondition("y").loopSide()).contains(LoopSide.TOP);
    }
}
