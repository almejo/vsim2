package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.ui.actions.StepReasons.WireChoice;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Why «Avanzar / Retroceder hasta que cambie» cannot run, every row of the table and in its order (spec §3.5). */
class StepReasonsWireTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final String PAUSE_FIRST = "Pausa la simulación primero";
    private static final String HISTORY_OFF = "Activa Simulación ▸ Guardar historia para volver atrás";
    private static final String OLDEST = "Es el paso más antiguo guardado";
    private static final String NO_WIRE = "Elige un cable primero";
    private static final String SEVERAL_NETS = "Elige un solo cable";
    private static final String NOT_DRIVEN = "Nada maneja este cable: no puede cambiar";
    private static final String STABLE = "Sin eventos pendientes: el circuito está estable";

    private static HistorySummary saved(long cursorEvents) {
        Optional<Position> oldest = Optional.of(new Position(0, 0));
        Optional<Position> cursor = Optional.of(new Position(cursorEvents, cursorEvents));
        return new HistorySummary(true, (int) cursorEvents, 100, LIMIT, oldest, cursor, cursor);
    }

    @Test
    void forwardEachRowOfTheTable() {
        assertThat(StepReasons.ofWireAdvance(true, WireChoice.CHOSEN, true, true)).contains(PAUSE_FIRST);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.NO_WIRE, true, true)).contains(NO_WIRE);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.DIFFERENT_NETS, true, true)).contains(SEVERAL_NETS);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.CHOSEN, false, true)).contains(NOT_DRIVEN);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.CHOSEN, true, false)).contains(STABLE);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.CHOSEN, true, true)).isEmpty();
    }

    @Test
    void forwardTheFirstRowThatAppliesWins() {
        assertThat(StepReasons.ofWireAdvance(true, WireChoice.NO_WIRE, false, false)).contains(PAUSE_FIRST);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.NO_WIRE, false, false)).contains(NO_WIRE);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.DIFFERENT_NETS, false, false)).contains(SEVERAL_NETS);
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.CHOSEN, false, false)).contains(NOT_DRIVEN);
    }

    @Test
    void backwardEachRowOfTheTable() {
        assertThat(StepReasons.ofWireRewind(true, saved(5), WireChoice.CHOSEN)).contains(PAUSE_FIRST);
        assertThat(StepReasons.ofWireRewind(false, HistorySummary.off(LIMIT), WireChoice.CHOSEN))
                .contains(HISTORY_OFF);
        assertThat(StepReasons.ofWireRewind(false, saved(0), WireChoice.CHOSEN)).contains(OLDEST);
        assertThat(StepReasons.ofWireRewind(false, saved(5), WireChoice.NO_WIRE)).contains(NO_WIRE);
        assertThat(StepReasons.ofWireRewind(false, saved(5), WireChoice.DIFFERENT_NETS)).contains(SEVERAL_NETS);
        assertThat(StepReasons.ofWireRewind(false, saved(5), WireChoice.CHOSEN)).isEmpty();
    }

    @Test
    void backwardTheFirstRowThatAppliesWins() {
        assertThat(StepReasons.ofWireRewind(true, HistorySummary.off(LIMIT), WireChoice.NO_WIRE))
                .contains(PAUSE_FIRST);
        assertThat(StepReasons.ofWireRewind(false, HistorySummary.off(LIMIT), WireChoice.NO_WIRE))
                .contains(HISTORY_OFF);
        assertThat(StepReasons.ofWireRewind(false, saved(0), WireChoice.NO_WIRE)).contains(OLDEST);
    }

    @Test
    void aBodyWithNoInstanceChosenSaysWhereToChooseOne() {
        assertThat(StepReasons.ofWireAdvance(false, WireChoice.NO_VALUES, true, true))
                .contains("Sin valores: elige una pieza en «Valores de»");
        assertThat(StepReasons.ofWireRewind(false, saved(5), WireChoice.NO_VALUES))
                .contains("Sin valores: elige una pieza en «Valores de»");
    }
}
