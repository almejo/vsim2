package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.addWire;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** Two views of one circuit on the real simulation thread: closing one leaves the search of the other alone. */
class WireSearchInTwoViewsTest {

    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private OpenDocument openDocument;
    private WireSearchSession closing;
    private WireSearchSession staying;
    private NetChangeRequest thatChanges;
    private NetChangeRequest thatNeverChanges;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        thatChanges = forwardOn(place(openDocument, StandardComponentTypes.CLOCK, 0, 0,
                Map.of("time-up", 3, "time-down", 2)));
        thatNeverChanges = forwardOn(place(openDocument, StandardComponentTypes.SWITCH, 0, 20, Map.of()));
        openDocument.pause();
        awaitSimulation(openDocument);
        closing = session();
        staying = session();
    }

    @AfterEach
    void close() {
        openDocument.close();
    }

    private NetChangeRequest forwardOn(Component part) {
        GridPoint pin = openDocument.registry().typeOf(part).pinLocation(part, 0);
        Wire wire = addWire(openDocument, pin.x(), pin.y(), pin.x() + 6, pin.y());
        String netId = openDocument.netlist().netForWire(wire.id()).orElseThrow().id().value();
        return new NetChangeRequest(netId, part.typeId(), false);
    }

    private WireSearchSession session() {
        return new WireSearchSession(WireSearchSession.Engine.of(openDocument), new NoStrip(), notice -> { }, ticker,
                ticker::now);
    }

    private static final class NoStrip implements WireSearchSession.Strip {
        @Override
        public void show(String text, Runnable onStop) {
            // nothing to show without a canvas
        }

        @Override
        public void hide() {
            // nothing was shown
        }
    }

    private Outcome outcomeOfTheLastSearch() {
        awaitSimulation(openDocument);
        return openDocument.latestNetChange().map(NetChangeReport::outcome).orElseThrow();
    }

    @Test
    void closingAViewWhoseSearchEndedUnseenLeavesTheOtherViewsSearchGoingOn() {
        closing.start(thatChanges);
        assertThat(outcomeOfTheLastSearch()).isEqualTo(Outcome.FOUND);
        staying.start(thatNeverChanges);

        closing.dispose();

        assertThat(outcomeOfTheLastSearch()).as("to its own limit, not stopped").isEqualTo(Outcome.LIMIT);
    }

    @Test
    void closingAViewWhoseSearchTheEngineHasNotBegunLeavesTheOneGoingOnAlone() {
        staying.start(thatNeverChanges);
        closing.start(thatChanges);

        closing.dispose();

        assertThat(outcomeOfTheLastSearch()).isEqualTo(Outcome.LIMIT);
    }

    @Test
    void closingTheViewThatSearchesStopsItsSearchEvenBeforeTheEngineBeginsIt() {
        closing.start(thatNeverChanges);

        closing.dispose();

        assertThat(outcomeOfTheLastSearch()).isEqualTo(Outcome.STOPPED);
    }
}
