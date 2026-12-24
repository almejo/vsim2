package cl.almejo.vsim.core.simulation;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.simulation.GameBoyCoreProblem.Cause;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What stops the core and what only warns, and the address a problem may or may not have. */
class GameBoyCoreProblemTest {

    private static final List<Cause> STOPPING = List.of(Cause.ILLEGAL_OPCODE, Cause.UNANSWERED_READ,
            Cause.CONFLICT_READ, Cause.UNDEFINED_READ, Cause.BUS_DURING_DMA);

    @Test
    void onlyTheCausesThatStopTheCoreAreErrors() {
        for (Cause cause : Cause.values()) {
            boolean stops = STOPPING.contains(cause);
            assertThat(cause.stopsTheCore()).as("%s stops the core", cause).isEqualTo(stops);
            assertThat(GameBoyCoreProblem.ofInput("cpu", cause).isWarning()).as("%s is a warning", cause)
                    .isEqualTo(!stops);
        }
    }

    @Test
    void aProblemOfAnInputHasNoAddressAndAStoppedCoreHasOne() {
        GameBoyCoreProblem input = GameBoyCoreProblem.ofInput("cpu", Cause.UNDEFINED_CLOCK);
        GameBoyCoreProblem stopped = GameBoyCoreProblem.of("cpu", Cause.ILLEGAL_OPCODE, 0);
        assertThat(input.hasAddress()).isFalse();
        assertThat(input.address()).isEqualTo(GameBoyCoreProblem.NO_ADDRESS);
        assertThat(stopped.hasAddress()).isTrue();
        assertThat(stopped.netId()).isEqualTo("game-boy-core:cpu:ILLEGAL_OPCODE");
    }
}
