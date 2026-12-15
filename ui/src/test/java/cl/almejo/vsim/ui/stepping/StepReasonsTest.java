package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Why a step forward or backward cannot run now, as its tooltip says it. */
class StepReasonsTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final boolean RUNNING = true;
    private static final boolean PAUSED = false;
    private static final String PAUSE_FIRST = "Pausa la simulación primero";

    private static HistorySummary at(long cursorEvents) {
        Optional<Position> oldest = Optional.of(new Position(0, 0));
        Optional<Position> cursor = Optional.of(new Position(cursorEvents, cursorEvents));
        return new HistorySummary(true, (int) cursorEvents, 100, LIMIT, oldest, cursor, cursor);
    }

    @Test
    void whileRunningEveryStepAsksToPauseFirst() {
        assertThat(StepReasons.ofEventStep(RUNNING, true)).isEqualTo(PAUSE_FIRST);
        assertThat(StepReasons.ofClockStep(RUNNING, false)).isEqualTo(PAUSE_FIRST);
        assertThat(StepReasons.ofEventRewind(RUNNING, at(5))).isEqualTo(PAUSE_FIRST);
        assertThat(StepReasons.ofClockRewind(RUNNING, at(5), true)).isEqualTo(PAUSE_FIRST);
        assertThat(StepReasons.ofEventRewind(RUNNING, HistorySummary.off(LIMIT))).isEqualTo(PAUSE_FIRST);
    }

    @Test
    void pausedTheEventStepNeedsSomethingPendingAndTheClockOnesAClock() {
        assertThat(StepReasons.ofEventStep(PAUSED, true)).isEmpty();
        assertThat(StepReasons.ofEventStep(PAUSED, false))
                .isEqualTo("Sin eventos pendientes: el circuito está estable");
        assertThat(StepReasons.ofClockStep(PAUSED, true)).isEmpty();
        assertThat(StepReasons.ofClockStep(PAUSED, false)).isEqualTo("El circuito no tiene reloj");
    }

    @Test
    void offTheHistoryAsksToSwitchItOnForEveryRewind() {
        assertThat(StepReasons.ofEventRewind(PAUSED, HistorySummary.off(LIMIT)))
                .isEqualTo("Activa Simulación ▸ Guardar historia para volver atrás");
        assertThat(StepReasons.ofClockRewind(PAUSED, HistorySummary.off(LIMIT), false))
                .isEqualTo("Activa Simulación ▸ Guardar historia para volver atrás");
    }

    @Test
    void atTheOldestStepItSaysSo() {
        assertThat(StepReasons.ofEventRewind(PAUSED, at(0))).isEqualTo("Es el paso más antiguo guardado");
        assertThat(StepReasons.ofClockRewind(PAUSED, at(0), true)).isEqualTo("Es el paso más antiguo guardado");
    }

    @Test
    void theClockRewindsAlsoNeedAClockAndTheEventOneDoesNot() {
        assertThat(StepReasons.ofEventRewind(PAUSED, at(5))).isEmpty();
        assertThat(StepReasons.ofClockRewind(PAUSED, at(5), false)).isEqualTo("El circuito no tiene reloj");
        assertThat(StepReasons.ofClockRewind(PAUSED, at(5), true)).isEmpty();
    }
}
