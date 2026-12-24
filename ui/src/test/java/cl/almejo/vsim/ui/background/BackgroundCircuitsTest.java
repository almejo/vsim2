package cl.almejo.vsim.ui.background;

import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.TimeUnit;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

/** Which open circuits simulate: the ones somebody has a reason to run, and what the tab's click changes. */
class BackgroundCircuitsTest {

    private final Queue<Runnable> later = new ArrayDeque<>();
    private final List<OpenDocument> open = new ArrayList<>();
    private boolean everyCircuit;
    private final BackgroundCircuits circuits = new BackgroundCircuits(() -> everyCircuit, () -> open, later::add);
    private OpenDocument circuit;

    @BeforeEach
    void create() {
        circuit = OpenDocument.createEmpty(StandardComponentTypes.registry());
        awaitRunning(true);
    }

    @AfterEach
    void close() {
        circuit.close();
    }

    private void openBehind() {
        open.add(circuit);
        circuits.refresh();
    }

    private void runLater() {
        while (!later.isEmpty()) {
            later.remove().run();
        }
    }

    private void awaitRunning(boolean running) {
        waitUntil(() -> circuit.latestSnapshot().running() == running);
    }

    private void awaitButton(Component button, Value value) {
        waitUntil(() -> new VisibleState.SwitchState(value)
                .equals(circuit.latestSnapshot().componentState(button.id().value())));
    }

    @Test
    void aCircuitOpenedBehindIsHeld() {
        openBehind();

        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
    }

    @Test
    void aHeldCircuitsTimeStopsAndGoesOnWhenItIsSeen() throws Exception {
        openBehind();
        circuit.requestHistorySummary().get(10, TimeUnit.SECONDS); // the hold, asked before, is in force
        Thread.sleep(100);
        long stopped = circuit.latestSnapshot().time();
        Thread.sleep(100);
        assertThat(circuit.latestSnapshot().time()).isEqualTo(stopped);

        circuits.addReason(circuit, Reason.IN_VIEW);

        waitUntil(() -> circuit.latestSnapshot().time() > stopped);
    }

    @ParameterizedTest
    @EnumSource(Reason.class)
    void anyReasonLetsItGoAtOnceAndItsEndHoldsItLater(Reason reason) {
        openBehind();

        Runnable takeBack = circuits.addReason(circuit, reason);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);

        takeBack.run();
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
        runLater();
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
    }

    @Test
    void twoWindowsShowingItAreTwoReasons() {
        openBehind();
        Runnable first = circuits.addReason(circuit, Reason.IN_VIEW);
        circuits.addReason(circuit, Reason.IN_VIEW);

        first.run();
        first.run();
        runLater();

        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
        assertThat(circuits.isInView(circuit)).isTrue();
    }

    @Test
    void movingToAComponentTabOfTheCircuitNeverHoldsIt() {
        circuit.execute(new PutDefinitionsCommand(List.of(new ComponentDefinition("pieza", "Pieza", "",
                new GridSize(4, 4), List.of(), new CircuitFragment(List.of(), List.of(), List.of())))));
        OpenDocument componentTab = circuit.openBody("pieza", Optional.empty());
        openBehind();
        Runnable main = circuits.addReason(circuit, Reason.IN_VIEW);
        List<CircuitState> told = new ArrayList<>();
        circuits.addListener(() -> told.add(circuits.stateOf(circuit)));

        main.run();
        circuits.addReason(componentTab, Reason.IN_VIEW);
        runLater();

        assertThat(told).isEmpty();
        assertThat(circuits.stateOf(componentTab)).isEqualTo(CircuitState.RUNNING);
        componentTab.close();
    }

    @Test
    void thePreferenceAppliesAtOnceBothWays() {
        openBehind();

        everyCircuit = true;
        circuits.refresh();
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);

        everyCircuit = false;
        circuits.refresh();
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
    }

    @Test
    void closingItForgetsThatItWasKeptAndItsReasons() {
        openBehind();
        circuits.keep(circuit, true);
        Runnable view = circuits.addReason(circuit, Reason.IN_VIEW);

        open.clear();
        circuits.refresh();
        view.run();
        runLater();

        assertThat(circuits.isKept(circuit)).isFalse();
        assertThat(circuits.isInView(circuit)).isFalse();
        openBehind();
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
    }

    @Test
    void aCircuitNoWindowHasIsNeverHeld() {
        Runnable view = circuits.addReason(circuit, Reason.IN_VIEW);

        view.run();
        runLater();

        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
    }

    @Test
    void aPushButtonHeldDownIsLetGoWhenTheCircuitIsHeld() {
        Component button = place(circuit, StandardComponentTypes.PUSH_BUTTON, 0, 0, Map.of());
        circuit.pressButton(button.id());
        awaitButton(button, Value.ONE);

        openBehind();
        circuits.addReason(circuit, Reason.IN_VIEW);

        awaitButton(button, Value.ZERO);
    }

    @Test
    void theClickPausesACircuitInView() {
        openBehind();
        circuits.addReason(circuit, Reason.IN_VIEW);
        long pauses = circuit.userPauses();

        circuits.toggle(circuit);

        awaitRunning(false);
        assertThat(circuit.userPauses()).isEqualTo(pauses + 1);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.PAUSED);
    }

    @Test
    void theClickStartsAPausedCircuitInViewWithoutKeepingIt() {
        openBehind();
        circuits.addReason(circuit, Reason.IN_VIEW);
        circuit.pause();
        awaitRunning(false);

        circuits.toggle(circuit);

        awaitRunning(true);
        assertThat(circuits.isKept(circuit)).isFalse();
    }

    @Test
    void theClickStartsAPausedCircuitOutOfViewAndKeepsIt() {
        openBehind();
        circuit.pause();
        awaitRunning(false);

        circuits.toggle(circuit);

        awaitRunning(true);
        assertThat(circuits.isKept(circuit)).isTrue();
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
    }

    @Test
    void theClickKeepsAHeldCircuitAndTheNextOneHoldsItAgain() {
        openBehind();

        circuits.toggle(circuit);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);

        circuits.toggle(circuit);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
        assertThat(circuits.isKept(circuit)).isFalse();
    }

    @Test
    void theClickPausesAKeptCircuitThatAnotherReasonAlsoRuns() {
        openBehind();
        circuits.keep(circuit, true);
        circuits.addReason(circuit, Reason.AI);

        circuits.toggle(circuit);

        awaitRunning(false);
        assertThat(circuits.isKept(circuit)).isTrue();
    }

    @Test
    void theClickPausesAKeptCircuitWhileThePreferenceRunsThemAll() {
        openBehind();
        circuits.keep(circuit, true);
        everyCircuit = true;
        circuits.refresh();

        circuits.toggle(circuit);

        awaitRunning(false);
    }

    @Test
    void theListenersHearWhatATabWouldShowOnly() {
        openBehind();
        List<CircuitState> told = new ArrayList<>();
        Runnable remove = circuits.addListener(() -> told.add(circuits.stateOf(circuit)));

        Runnable view = circuits.addReason(circuit, Reason.IN_VIEW);
        circuits.refresh();
        view.run();
        runLater();
        remove.run();
        circuits.keep(circuit, true);

        assertThat(told).containsExactly(CircuitState.RUNNING, CircuitState.HELD);
    }

    @Test
    void theListenersHearACircuitOutOfViewThatPausedByItself() {
        openBehind();
        circuits.keep(circuit, true);
        List<CircuitState> told = new ArrayList<>();
        circuits.addListener(() -> told.add(circuits.stateOf(circuit)));

        circuit.pause();
        awaitRunning(false);
        circuits.tellStarts();
        circuits.tellStarts();

        assertThat(told).containsExactly(CircuitState.PAUSED);
    }
}
