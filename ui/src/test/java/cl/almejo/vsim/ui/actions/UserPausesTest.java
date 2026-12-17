package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Which pauses are the user's: a search for a wire's change tells «Detuviste la búsqueda» only for those, not for the
 * AI's pause nor for the first step of a drag of the waveforms.
 */
class UserPausesTest {

    private final OpenDocument circuit = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private EditorView view;

    @BeforeEach
    void create() {
        view = new EditorView(circuit, PainterRegistry.standard(), ColorScheme.LIGHT, NO_WINDOW);
    }

    @AfterEach
    void close() {
        view.dispose();
        circuit.close();
    }

    @Test
    void thePauseActionCountsAsTheUsers() {
        perform(view.actions().pause());
        awaitSimulation(circuit);

        assertThat(circuit.userPauses()).isEqualTo(1);
    }

    @Test
    void aPauseOfTheDocumentAsTheAiAsksForItIsNotTheUsers() {
        circuit.pause();
        awaitSimulation(circuit);

        assertThat(circuit.userPauses()).isZero();
    }

    @Test
    void theFirstStepOfADragOfTheWaveformsIsNotTheUsersPauseEither() {
        circuit.pause();
        circuit.setHistory(true, HistoryLimits.of(64L * 1024 * 1024));
        circuit.resume();
        awaitSimulation(circuit);

        circuit.goToTime(0);
        circuit.endTravel();
        awaitSimulation(circuit);

        assertThat(circuit.userPauses()).isZero();
    }
}
