package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «Sistema Game Boy»'s inputs that are not a 0 or a 1 go to the Problemas list as warnings, as the core's do (the
 * user, 2026-12-22: problems are never only on the face); a bus the core let go for the DMA (RD and WR in Z) is no
 * access and no problem.
 */
class GameBoySystemProblemsTest {

    private static List<GameBoySystemProblem.Cause> causes(GameBoySystemRig rig) {
        return rig.engine().snapshot().problems().stream().filter(GameBoySystemProblem.class::isInstance)
                .map(problem -> ((GameBoySystemProblem) problem).cause()).toList();
    }

    @Test
    void aBusReleasedForTheDmaIsNoAccessAndNoProblem() {
        GameBoySystemRig rig = new GameBoySystemRig(false);

        rig.set("A", Value.highImpedance(16));
        rig.set("RD", Value.HIGH_IMPEDANCE);
        rig.set("WR", Value.HIGH_IMPEDANCE);
        rig.edge();

        assertThat(rig.shown().accessUndefined()).isFalse();
        assertThat(causes(rig)).isEmpty();
    }

    @Test
    void anAddressNobodyDrivesIsNoProblemWhileNothingIsRead() {
        GameBoySystemRig rig = new GameBoySystemRig(false);

        rig.set("A", Value.highImpedance(16));
        rig.edge();

        assertThat(causes(rig)).isEmpty();
    }

    @Test
    void aReadOfAnUndefinedAddressIsAWarningUntilTheAddressIsDefinedAgain() {
        GameBoySystemRig rig = new GameBoySystemRig(false);

        rig.set("A", Value.highImpedance(16));
        rig.set("RD", 1);
        rig.edge();

        assertThat(causes(rig)).containsExactly(GameBoySystemProblem.Cause.UNDEFINED_ACCESS);
        assertThat(rig.engine().snapshot().problems()).filteredOn(GameBoySystemProblem.class::isInstance)
                .allMatch(problem -> ((GameBoySystemProblem) problem).isWarning());

        rig.set("A", 0xFF04);
        rig.edge();

        assertThat(causes(rig)).isEmpty();
    }

    @Test
    void anUndefinedResetIsAWarning() {
        GameBoySystemRig rig = new GameBoySystemRig(false);

        rig.set("RST", Value.HIGH_IMPEDANCE);
        rig.edge();

        assertThat(causes(rig)).containsExactly(GameBoySystemProblem.Cause.UNDEFINED_RESET);
    }

    @Test
    void aClockDrivenUndefinedIsAWarningUntilItIsDefinedAgain() {
        GameBoySystemRig rig = new GameBoySystemRig(false);

        rig.set("CLK", Value.HIGH_IMPEDANCE);

        assertThat(causes(rig)).containsExactly(GameBoySystemProblem.Cause.UNDEFINED_CLOCK);

        rig.set("CLK", Value.ZERO);

        assertThat(causes(rig)).isEmpty();
    }

    @Test
    void eachProblemIsKeyedByThePartAndTheCause() {
        GameBoySystemProblem problem = GameBoySystemProblem.of("s1", GameBoySystemProblem.Cause.UNDEFINED_RESET);

        assertThat(problem.netId()).isEqualTo("game-boy-system:s1:UNDEFINED_RESET");
        assertThat(problem.componentId()).isEqualTo("s1");
    }
}
