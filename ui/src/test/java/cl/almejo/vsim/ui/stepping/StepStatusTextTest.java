package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.ClockEdge;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class StepStatusTextTest {

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static StepResult step(long fromTime, long time) {
        return new StepResult(fromTime, time, Set.of("n1"), OptionalLong.of(time + 1));
    }

    @Test
    void theNextEventTimeGroupedAsTheStatusBarsTimeBesideIt() {
        assertThat(StepStatusText.of(1_234, step(1_234, 1_234), OptionalLong.of(1_235)))
                .isEqualTo("próximo: 1.235");
        assertThat(StepStatusText.inFull(1_234, step(1_230, 1_234), OptionalLong.of(1_235))).as("the tooltip")
                .isEqualTo("(+4) · próximo evento: t = 1.235");
        assertThat(StepStatusText.inFull(1_234, step(1_230, 1_234), OptionalLong.of(1_235)))
                .endsWith(Messages.format("status.time", 1_235L));
        Messages.initialize(Locale.ENGLISH);
        assertThat(StepStatusText.of(1_235, step(1_000_235, 1_235), OptionalLong.of(1_236)))
                .isEqualTo("(−999,000) · next: 1,236");
    }

    @Test
    void rightAfterAStepThatMovedTimeTheJumpIsShown() {
        assertThat(StepStatusText.of(2_000, step(1_000, 2_000), OptionalLong.of(3_000)))
                .isEqualTo("(+1.000) · próximo: 3.000");
        assertThat(StepStatusText.of(2_000, step(2_000, 2_000), OptionalLong.of(2_001)))
                .as("a click while paused does not move time").isEqualTo("próximo: 2.001");
        assertThat(StepStatusText.of(2_010, step(1_000, 2_000), OptionalLong.of(3_000)))
                .as("after Paso the old jump is gone").isEqualTo("próximo: 3.000");
    }

    @Test
    void rightAfterARewindTheJumpBackIsShown() {
        assertThat(StepStatusText.of(1_000, step(3_000, 1_000), OptionalLong.of(1_001)))
                .isEqualTo("(−2.000) · próximo: 1.001");
    }

    private static StepResult edgeStep(long fromTime, long time, ClockEdge edge) {
        return new StepResult(fromTime, time, Set.of("clock"), OptionalLong.of(time + 2), Optional.of(edge));
    }

    @Test
    void rightAfterAnEdgeStepTheEdgeIsNamed() {
        assertThat(StepStatusText.of(40, edgeStep(30, 40, ClockEdge.RISING), OptionalLong.of(45)))
                .isEqualTo("(+10) · flanco de subida · próximo: 45");
        assertThat(StepStatusText.of(40, edgeStep(30, 40, ClockEdge.FALLING), OptionalLong.of(45)))
                .isEqualTo("(+10) · flanco de bajada · próximo: 45");
        assertThat(StepStatusText.of(40, edgeStep(30, 40, ClockEdge.BOTH), OptionalLong.of(45)))
                .isEqualTo("(+10) · flanco de subida y de bajada · próximo: 45");
        assertThat(StepStatusText.of(45, edgeStep(30, 40, ClockEdge.RISING), OptionalLong.of(50)))
                .as("after the next step the edge is gone").isEqualTo("próximo: 50");
        Messages.initialize(Locale.ENGLISH);
        assertThat(StepStatusText.of(40, edgeStep(30, 40, ClockEdge.BOTH), OptionalLong.of(45)))
                .isEqualTo("(+10) · rising and falling edge · next: 45");
    }

    @Test
    void withNothingPendingTheCircuitIsStable() {
        assertThat(StepStatusText.of(7, step(6, 7), OptionalLong.empty()))
                .isEqualTo("Sin eventos pendientes: el circuito está estable");
        Messages.initialize(Locale.ENGLISH);
        assertThat(StepStatusText.of(7, step(7, 7), OptionalLong.of(8))).isEqualTo("next: 8");
    }
}
