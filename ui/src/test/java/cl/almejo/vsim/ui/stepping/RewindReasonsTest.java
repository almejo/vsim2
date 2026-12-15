package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class RewindReasonsTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final boolean IN_STEP_MODE = true;

    private static HistorySummary at(long cursorEvents) {
        Optional<Position> oldest = Optional.of(new Position(0, 0));
        Optional<Position> cursor = Optional.of(new Position(cursorEvents, cursorEvents));
        return new HistorySummary(true, (int) cursorEvents, 100, LIMIT, oldest, cursor, cursor);
    }

    @Test
    void outsideTheStepModeTheyAskForItLikeTheForwardSteps() {
        assertThat(RewindReasons.ofEventRewind(at(5), false)).isEqualTo("Activa Simulación ▸ Paso a paso");
        assertThat(RewindReasons.ofClockRewind(at(5), false, true)).isEqualTo("Activa Simulación ▸ Paso a paso");
        assertThat(RewindReasons.ofEventRewind(HistorySummary.off(LIMIT), false))
                .isEqualTo("Activa Simulación ▸ Paso a paso");
    }

    @Test
    void offTheHistoryAsksToSwitchItOnForEveryRewind() {
        assertThat(RewindReasons.ofEventRewind(HistorySummary.off(LIMIT), IN_STEP_MODE))
                .isEqualTo("Activa Simulación ▸ Guardar historia para volver atrás");
        assertThat(RewindReasons.ofClockRewind(HistorySummary.off(LIMIT), IN_STEP_MODE, false))
                .isEqualTo("Activa Simulación ▸ Guardar historia para volver atrás");
    }

    @Test
    void atTheOldestStepItSaysSo() {
        assertThat(RewindReasons.ofEventRewind(at(0), IN_STEP_MODE)).isEqualTo("Es el paso más antiguo guardado");
        assertThat(RewindReasons.ofClockRewind(at(0), IN_STEP_MODE, true)).isEqualTo("Es el paso más antiguo guardado");
    }

    @Test
    void theClockRewindsAlsoNeedAClockAndTheEventOneDoesNot() {
        assertThat(RewindReasons.ofEventRewind(at(5), IN_STEP_MODE)).isEmpty();
        assertThat(RewindReasons.ofClockRewind(at(5), IN_STEP_MODE, false)).isEqualTo("El circuito no tiene reloj");
        assertThat(RewindReasons.ofClockRewind(at(5), IN_STEP_MODE, true)).isEmpty();
    }
}
