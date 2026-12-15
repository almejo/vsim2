package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.command.CompositeCommand;
import cl.almejo.vsim.core.command.MoveElementsCommand;
import cl.almejo.vsim.core.command.SetLabelCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the user (or the AI) does while the simulation plays backwards leaves the document, the simulation and the undo
 * stack as pausing first, at the same instant, and then doing it: the same action is done on a twin circuit paused
 * there.
 */
class OpenDocumentPlaybackTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final String VALUE = StandardComponentTypes.VALUE;

    private final List<Circuit> opened = new ArrayList<>();

    @AfterEach
    void close() {
        opened.forEach(circuit -> circuit.document.close());
    }

    /** What is compared: the saved file, the simulation, the saved history and the undo stack. */
    private record Outcome(String file, Map<String, Object> states, Map<String, Object> nets, long time,
                           boolean running, boolean canRewind, boolean hasFuture, Optional<String> notice,
                           Optional<String> undo, boolean canRedo, boolean modified) {
    }

    /** A switch clicked from 0 to 1 at about t = 500 of a clock's run, kept in the history, and a Teclado. */
    private final class Circuit {
        private final OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
        private final Component toggle;
        private final Component keyboard;

        private Circuit() {
            opened.add(this);
            toggle = place(document, StandardComponentTypes.SWITCH, 0, 0, Map.of(VALUE, "0"));
            keyboard = place(document, StandardComponentTypes.KEYBOARD, 20, 0, Map.of());
            place(document, StandardComponentTypes.CLOCK, 0, 6, Map.of("time-up", 3, "time-down", 2));
            onEventThread(() -> {
                document.pause();
                document.restart(); // it ran for a moment when it opened: every twin starts at t = 0
                document.setHistory(true, HistoryLimits.of(LIMIT));
            });
            advance(200);
            onEventThread(() -> document.interact(toggle.id()));
            advance(20);
            settle();
        }

        private void advance(int events) {
            onEventThread(() -> {
                for (int event = 0; event < events; event++) {
                    document.advanceToNextEvent();
                }
            });
            settle();
        }

        private void settle() {
            awaitSimulation(document);
            onEventThread(() -> { });
            onEventThread(() -> { });
            awaitSimulation(document);
        }

        private boolean showsTheSwitchBeforeItsClick() {
            SimulationSnapshot shown = document.latestSnapshot();
            return document.playingBackward() && shown.time() < 480;
        }

        private void playBack() {
            document.setSpeed(1.0);
            document.playBackward();
        }

        /** Paused where a playback that showed {@code time} stopped. */
        private void pausedAt(long time) {
            onEventThread(document::pause);
            while (document.latestSnapshot().time() > time) {
                onEventThread(() -> document.rewind(RewindKind.EVENT));
                settle();
            }
            assertThat(document.latestSnapshot().time()).isEqualTo(time);
            // the speed is the document's, an edit of its own: the same as the one played back
            onEventThread(() -> document.setSpeed(1.0));
        }

        private Outcome outcome() {
            SimulationSnapshot snapshot = document.latestSnapshot();
            Map<String, Object> states = new TreeMap<>();
            snapshot.componentStates().forEach((id, state) -> states.put(id, shown(state)));
            return new Outcome(document.serialized(), states, new TreeMap<>(snapshot.netValues()), snapshot.time(),
                    snapshot.running(), document.latestHistory().canRewind(), document.latestHistory().hasFuture(),
                    document.latestHistoryNotice().map(HistoryNotice::clearReason).map(String::valueOf),
                    document.history().undoDescription(), document.history().canRedo(), document.isModified());
        }
    }

    /** A Teclado's state without its version, which also counts what was re-simulated. */
    private static Object shown(VisibleState state) {
        return state instanceof VisibleState.KeyboardState keys ? keys.queue() : state;
    }

    private static void onEventThread(Runnable work) {
        try {
            SwingUtilities.invokeAndWait(work);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        } catch (java.lang.reflect.InvocationTargetException exception) {
            throw new AssertionError(exception.getCause());
        }
    }

    /** The outcome of {@code action} during a playback, compared with it on a circuit paused at the same instant. */
    private Circuit assertAsPausingFirst(Consumer<Circuit> action) {
        Circuit played = new Circuit();
        onEventThread(played::playBack);
        waitUntil(played::showsTheSwitchBeforeItsClick);
        onEventThread(() -> action.accept(played));
        return assertAsPaused(played, action);
    }

    private Circuit assertAsPaused(Circuit played, Consumer<Circuit> action) {
        played.settle();
        assertThat(played.document.playingBackward()).isFalse();
        Circuit paused = new Circuit();
        paused.pausedAt(played.document.latestSnapshot().time());
        onEventThread(() -> action.accept(paused));
        paused.settle();
        assertThat(played.outcome()).isEqualTo(paused.outcome());
        played.advance(50);
        paused.advance(50);
        assertThat(played.outcome()).as("going on from there").isEqualTo(paused.outcome());
        return played;
    }

    /** The value the simulation shows the switch at. */
    private static Value shownValue(Circuit circuit) {
        return ((VisibleState.SwitchState) circuit.document.latestSnapshot()
                .componentState(circuit.toggle.id().toString())).value();
    }

    private static Object storedValue(Circuit circuit) {
        return circuit.document.document().component(circuit.toggle.id()).orElseThrow().parameters().get(VALUE);
    }

    @Test
    void aClickOnASwitchIsOneEditOfTheValueShown() {
        Circuit played = assertAsPausingFirst(circuit -> circuit.document.interact(circuit.toggle.id()));

        assertThat(storedValue(played)).isEqualTo("1");
    }

    @Test
    void aClickOnOneBitOfASwitchIsOneEditOfTheValueShown() {
        assertAsPausingFirst(circuit -> circuit.document.interactBit(circuit.toggle.id(), 0));
    }

    @Test
    void movingAPartKeepsTheHistoryAndTheValueShown() {
        Circuit played = assertAsPausingFirst(circuit -> circuit.document.execute(
                MoveElementsCommand.nudge(List.of(circuit.toggle.id()), 0, -4)));

        assertThat(storedValue(played)).as("going on may have repeated the click")
                .isEqualTo(shownValue(played).toString());
        assertThat(played.document.latestHistoryNotice()).isEmpty();
    }

    @Test
    void undoingTheClick() {
        assertAsPausingFirst(circuit -> circuit.document.history().undo());
    }

    @Test
    void undoingAndRedoingTheClick() {
        assertAsPausingFirst(circuit -> {
            circuit.document.history().undo();
            circuit.document.history().redo();
        });
    }

    @Test
    void aValueTypedInThePropertiesPanel() {
        Circuit played = assertAsPausingFirst(circuit -> {
            ComponentType type = circuit.document.registry().require(StandardComponentTypes.SWITCH);
            Map<String, Object> values = new TreeMap<>(type.resolveParameters(
                    circuit.document.document().component(circuit.toggle.id()).orElseThrow().parameters()));
            values.put(VALUE, "Z");
            circuit.document.execute(new ChangeParametersCommand(circuit.toggle.id(), type, values));
        });

        assertThat(storedValue(played)).isEqualTo("Z");
    }

    @Test
    void typingInATeclado() {
        assertAsPausingFirst(circuit ->
                circuit.document.typeBytes(circuit.keyboard.id().value(), new byte[]{'a'}));
    }

    @Test
    void anEditOfTheAiThatTheSimulationDoesNotSee() {
        assertAsPausingFirst(circuit -> circuit.document.history().execute(new CompositeCommand("command.configure",
                List.of(new SetLabelCommand(circuit.keyboard.id(), "teclado")))));
    }

    @Test
    void anEditOfTheAiThatAddsAPart() {
        Circuit played = assertAsPausingFirst(circuit -> {
            ComponentType type = circuit.document.registry().require(StandardComponentTypes.LED);
            circuit.document.history().execute(new CompositeCommand("command.configure", List.of(
                    new AddElementsCommand(List.of(type.newComponent(circuit.document.document().newComponentId(),
                            new GridPoint(30, 30), Rotation.R0, Map.of(), ""))))));
        });

        assertThat(storedValue(played)).isEqualTo("0");
    }

    @Test
    void theDocumentFollowsTheValuesShownWhilePlayingSoASavedFileAgreesWithTheCanvas() {
        Circuit played = new Circuit();
        assertThat(storedValue(played)).isEqualTo("1");

        onEventThread(played::playBack);
        waitUntil(played::showsTheSwitchBeforeItsClick);
        onEventThread(() -> { });

        assertThat(storedValue(played)).isEqualTo("0");
        assertThat(played.document.playingBackward()).isTrue();
        assertThat(played.document.history().undoDescription()).as("no undo step of its own")
                .isEqualTo(new Circuit().document.history().undoDescription());
    }

    @Test
    void aClickTheEventThreadMakesBeforeItHeardOfAnyInstantStopsWhereTheDocumentIs() {
        Circuit played = new Circuit();
        Consumer<Circuit> click = circuit -> circuit.document.interact(circuit.toggle.id());
        onEventThread(() -> {
            played.playBack();
            waitUntil(played::showsTheSwitchBeforeItsClick); // the document could not follow: still at the start
            click.accept(played);
        });

        assertAsPaused(played, click);
    }

    @Test
    void aMoveMadeAfterThePlaybackReachedTheOldestStepUnheardGoesBackToWhereTheDocumentIs() {
        Circuit played = new Circuit();
        Consumer<Circuit> move = circuit -> circuit.document.execute(
                MoveElementsCommand.nudge(List.of(circuit.toggle.id()), 0, -4));
        onEventThread(() -> {
            played.document.setSpeed(1000.0);
            played.document.playBackward();
            waitUntil(() -> played.document.oldestReachedSequence() > 0);
            played.document.setSpeed(1.0);
            move.accept(played);
        });

        assertAsPaused(played, move);
    }

    @Test
    void whenItStopsByItselfTheDocumentHasTheValuesOfTheOldestStep() {
        Circuit played = new Circuit();
        onEventThread(() -> {
            played.document.setSpeed(1000.0);
            played.document.playBackward();
        });
        waitUntil(() -> played.document.oldestReachedSequence() > 0);
        played.settle();

        assertThat(storedValue(played)).isEqualTo("0");
        assertThat(played.document.latestHistory().canRewind()).isFalse();
    }

    @Test
    void pausingLeavesTheDocumentWithTheValuesShown() {
        Circuit played = new Circuit();
        onEventThread(played::playBack);
        waitUntil(played::showsTheSwitchBeforeItsClick);
        onEventThread(played.document::pause);
        played.settle();

        assertThat(storedValue(played)).isEqualTo("0");
        assertThat(played.document.latestHistory().hasFuture()).isTrue();
    }

    @Test
    void goingForwardAgainOverAClickTheDocumentFollowsTheSwitch() {
        Circuit circuit = new Circuit();
        circuit.pausedAt(450);
        assertThat(storedValue(circuit)).isEqualTo("0");

        Optional<String> undo = circuit.document.history().undoDescription();

        circuit.advance(60);

        assertThat(circuit.document.history().undoDescription()).as("no new undo step").isEqualTo(undo);
        assertThat(circuit.document.latestHistoryNotice()).as("nothing lost").isEmpty();
        assertThat(shownValue(circuit)).isEqualTo(Value.ONE);
        assertThat(storedValue(circuit)).isEqualTo("1");
    }
}
