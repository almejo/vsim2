package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.ClockEdgeMode;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** What reaches the document, and back, when the simulation goes back (spec 2026-12-14-volver-atras-design §4.10). */
class OpenDocumentRewindTest {

    private static final long LIMIT = 64L * 1024 * 1024;

    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());

    @AfterEach
    void close() {
        openDocument.close();
    }

    private void edge() {
        openDocument.advanceToNextClockEdge(ClockEdgeMode.ANY);
        awaitSimulation(openDocument);
    }

    @Test
    void aWriteBackThatArrivesAfterTheNextRewindChangesNothingInTheSimulation() throws Exception {
        Component toggle = place(openDocument, StandardComponentTypes.SWITCH, 0, 0,
                Map.of(StandardComponentTypes.VALUE, "0"));
        place(openDocument, StandardComponentTypes.CLOCK, 0, 6, Map.of("time-up", 3, "time-down", 2));
        SwingUtilities.invokeAndWait(() -> openDocument.pause());
        awaitSimulation(openDocument);
        SwingUtilities.invokeAndWait(() -> openDocument.setHistory(true, HistoryLimits.of(LIMIT)));
        edge();
        openDocument.interact(toggle.id()); // 0 -> 1
        awaitSimulation(openDocument);
        edge();
        openDocument.interact(toggle.id()); // 1 -> 0
        awaitSimulation(openDocument);
        edge();
        SwingUtilities.invokeAndWait(() -> openDocument.rewind(RewindKind.CLOCK_EDGE));
        SwingUtilities.invokeAndWait(() -> openDocument.rewind(RewindKind.CLOCK_EDGE));
        awaitSimulation(openDocument);
        SwingUtilities.invokeAndWait(() -> { });
        assertThat(openDocument.latestHistory().hasFuture()).isTrue();

        // F4 held down: the first rewind's write-back reaches the EDT after the second rewind ran, then the second's
        SwingUtilities.invokeAndWait(() -> {
            openDocument.followRewoundLiveValues(Map.of(toggle.id().value(),
                    Map.of(StandardComponentTypes.VALUE, "1")));
            openDocument.followRewoundLiveValues(Map.of(toggle.id().value(),
                    Map.of(StandardComponentTypes.VALUE, "0")));
        });
        awaitSimulation(openDocument);

        assertThat(openDocument.latestHistory().hasFuture()).as("no input the user never made").isTrue();
        assertThat(openDocument.latestHistoryNotice()).as("nothing discarded").isEmpty();
    }
}
