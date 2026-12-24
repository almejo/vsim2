package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «Sonido Game Boy»'s inputs that are not a 0 or a 1 go to the Problemas list as warnings (CLK, RST, DIV and the
 * address and strobes of an access); a bus the core let go for the DMA is no access and no problem.
 */
class GameBoySoundProblemsTest {

    private final GameBoySoundRig rig = new GameBoySoundRig();

    private List<GameBoySoundProblem.Cause> causes() {
        return rig.engine().snapshot().problems().stream().filter(GameBoySoundProblem.class::isInstance)
                .map(problem -> ((GameBoySoundProblem) problem).cause()).toList();
    }

    @Test
    void aCleanPartHasNoProblems() {
        rig.edges(3);

        assertThat(causes()).isEmpty();
    }

    @Test
    void aBusReleasedForTheDmaIsNoAccessAndNoProblem() {
        rig.set("A", Value.highImpedance(16));
        rig.set("RD", Value.HIGH_IMPEDANCE);
        rig.set("WR", Value.HIGH_IMPEDANCE);
        rig.edge();

        assertThat(causes()).isEmpty();
    }

    @Test
    void aReadOfAnUndefinedAddressIsAWarningUntilTheAddressIsDefinedAgain() {
        rig.set("A", Value.highImpedance(16));
        rig.set("RD", 1);
        rig.edge();

        assertThat(causes()).containsExactly(GameBoySoundProblem.Cause.UNDEFINED_ACCESS);
        assertThat(rig.engine().snapshot().problems()).filteredOn(GameBoySoundProblem.class::isInstance)
                .allMatch(problem -> ((GameBoySoundProblem) problem).isWarning());

        rig.set("A", 0xFF26);
        rig.edge();

        assertThat(causes()).isEmpty();
    }

    @Test
    void anUndefinedResetIsAProblemAtTheEdge() {
        rig.set("RST", Value.HIGH_IMPEDANCE);
        rig.edge();

        assertThat(causes()).containsExactly(GameBoySoundProblem.Cause.UNDEFINED_RESET);
    }

    @Test
    void anUndefinedDivIsAProblemWhileItLasts() {
        rig.set("DIV", Value.HIGH_IMPEDANCE);

        assertThat(causes()).containsExactly(GameBoySoundProblem.Cause.UNDEFINED_DIVIDER);

        rig.set("DIV", 0);

        assertThat(causes()).isEmpty();
    }

    @Test
    void aClockDrivenUndefinedIsAWarningUntilItIsDefinedAgain() {
        rig.set("CLK", Value.HIGH_IMPEDANCE);

        assertThat(causes()).containsExactly(GameBoySoundProblem.Cause.UNDEFINED_CLOCK);

        rig.set("CLK", Value.ZERO);

        assertThat(causes()).isEmpty();
    }

    @Test
    void eachProblemIsKeyedByThePartAndTheCause() {
        GameBoySoundProblem problem = GameBoySoundProblem.of("s1", GameBoySoundProblem.Cause.UNDEFINED_DIVIDER);

        assertThat(problem.netId()).isEqualTo("game-boy-sound:s1:UNDEFINED_DIVIDER");
        assertThat(problem.componentId()).isEqualTo("s1");
    }
}
