package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.ui.machine.MachineFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** «Arrastrar las ondas» from the document: what going to a time does to a run, a playback and the switches. */
class OpenDocumentTravelTest {

    private static final HistoryLimits LIMITS = HistoryLimits.of(64L * 1024 * 1024);
    private static final String VALUE = StandardComponentTypes.VALUE;

    private OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());

    @AfterEach
    void close() {
        openDocument.close();
    }

    private static void onEventThread(Runnable work) {
        try {
            SwingUtilities.invokeAndWait(work);
        } catch (InterruptedException | InvocationTargetException exception) {
            throw new AssertionError(exception);
        }
    }

    /** A clock and a switch, {@code units} of time kept in the history from 0, paused. */
    private Component recorded(long units) {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of(VALUE, "0"));
        place(openDocument, StandardComponentTypes.CLOCK, 0, 6, Map.of("time-up", 50, "time-down", 50));
        onEventThread(() -> {
            openDocument.pause();
            openDocument.restart();
            openDocument.setHistory(true, LIMITS);
            openDocument.step(units);
        });
        awaitSimulation(openDocument);
        return toggle;
    }

    @Test
    void itPausesARunAndGoesThere() {
        recorded(1_000);
        onEventThread(() -> {
            openDocument.resume();
            openDocument.goToTime(330);
            openDocument.endTravel();
        });

        assertThat(awaitSimulation(openDocument).time()).isEqualTo(330);
        assertThat(openDocument.latestSnapshot().running()).isFalse();
    }

    @Test
    void itStopsAPlaybackAndGoesThere() {
        recorded(1_000);
        onEventThread(() -> {
            openDocument.setSpeed(0.1);
            openDocument.playBackward();
        });
        awaitSimulation(openDocument);
        onEventThread(() -> openDocument.goToTime(330));

        assertThat(awaitSimulation(openDocument).time()).isEqualTo(330);
        assertThat(openDocument.playingBackward()).isFalse();
    }

    @Test
    void withTheHistoryOffNothingHappensNotEvenThePause() {
        place(openDocument, StandardComponentTypes.CLOCK, 0, 6, Map.of());
        onEventThread(openDocument::resume);
        onEventThread(() -> openDocument.goToTime(0));

        assertThat(awaitSimulation(openDocument).running()).isTrue();
    }

    @Test
    void theSwitchesFollowInTheDocumentWithNoUndoStep() {
        Component toggle = recorded(500);
        onEventThread(() -> openDocument.interact(toggle.id())); // 0 → 1 at t = 500
        onEventThread(() -> openDocument.step(500));
        awaitSimulation(openDocument);
        Optional<String> undo = openDocument.history().undoDescription();
        onEventThread(() -> openDocument.goToTime(200));
        awaitSimulation(openDocument);
        onEventThread(() -> { }); // the values follow on the event thread

        assertThat(openDocument.document().component(toggle.id()).orElseThrow().parameters().get(VALUE))
                .isIn("0", 0);
        assertThat(openDocument.history().undoDescription()).isEqualTo(undo);
        assertThat(openDocument.latestHistory().hasFuture()).as("nothing was discarded").isTrue();
    }

    @Test
    void theNextTravelPausesAgain() {
        recorded(1_000);
        onEventThread(() -> {
            openDocument.goToTime(300);
            openDocument.endTravel();
            openDocument.resume();
            openDocument.goToTime(400);
            openDocument.endTravel();
        });

        assertThat(awaitSimulation(openDocument).time()).isEqualTo(400);
    }

    @Test
    void aComponentTabTakesItsCircuitThere() {
        openDocument.close();
        openDocument = MachineFixtures.circuitWithGeneratedMachines(1);
        OpenDocument body = openDocument.openBody(MachineFixtures.DEFINITION_ID,
                Optional.of(MachineFixtures.copies(openDocument).get(0)));
        try {
            onEventThread(() -> {
                openDocument.pause();
                openDocument.restart();
                openDocument.setHistory(true, LIMITS);
                openDocument.step(5_000);
            });
            awaitSimulation(openDocument);
            onEventThread(() -> {
                body.resume();
                body.goToTime(1_234);
                body.endTravel();
            });

            assertThat(awaitSimulation(openDocument).time()).isEqualTo(1_234);
            assertThat(body.latestSnapshot().running()).isFalse();
        } finally {
            body.close();
        }
    }
}
