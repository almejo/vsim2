package cl.almejo.vsim.ui.background;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.TaskInfo;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;

/** How long a circuit out of view simulates for the AI: its whole task, or a minute after its last call. */
class AiCircuitsTest {

    private static final DocumentId CIRCUIT_ID = new DocumentId("circuit-1");
    private static final TaskInfo TASK = new TaskInfo("task-1", CIRCUIT_ID, "probar");

    /** What waits for the test's clock to pass its time. */
    private record Waiting(long at, Runnable task) {
    }

    private long now;
    private final List<Waiting> waiting = new ArrayList<>();
    private OpenDocument circuit;
    private BackgroundCircuits circuits;
    private AiCircuits ai;

    @BeforeEach
    void openBehind() {
        circuit = OpenDocument.createEmpty(StandardComponentTypes.registry());
        waitUntil(() -> circuit.latestSnapshot().running());
        circuits = new BackgroundCircuits(() -> false, () -> List.of(circuit), Runnable::run);
        circuits.refresh();
        ai = new AiCircuits(circuits, this::after);
    }

    @AfterEach
    void close() {
        circuit.close();
    }

    private Runnable after(int milliseconds, Runnable task) {
        Waiting added = new Waiting(now + milliseconds, task);
        waiting.add(added);
        return () -> waiting.remove(added);
    }

    private void advanceSeconds(int seconds) {
        now += seconds * 1_000L;
        for (Waiting due : List.copyOf(waiting)) {
            if (due.at() <= now && waiting.remove(due)) {
                due.task().run();
            }
        }
    }

    @Test
    void aCallLetsTheCircuitGoForOneMinute() {
        ai.touched(CIRCUIT_ID, circuit);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
        assertThat(circuits.runsOnlyForTheAi(circuit)).isTrue();

        advanceSeconds(59);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
        advanceSeconds(2);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
        assertThat(circuits.runsOnlyForTheAi(circuit)).isFalse();
    }

    @Test
    void anotherCallStartsTheMinuteAgain() {
        ai.touched(CIRCUIT_ID, circuit);
        advanceSeconds(50);
        ai.touched(CIRCUIT_ID, circuit);

        advanceSeconds(50);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
        advanceSeconds(11);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
        assertThat(waiting).isEmpty();
    }

    @Test
    void aTaskKeepsItGoingUntilItEnds() {
        ai.touched(CIRCUIT_ID, circuit);
        ai.taskStarted(TASK);

        advanceSeconds(600);
        assertThat(circuits.stateOf(circuit)).as("with no call since it began").isEqualTo(CircuitState.RUNNING);
        ai.touched(CIRCUIT_ID, circuit);
        advanceSeconds(600);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);

        ai.taskEnded(TASK);
        advanceSeconds(1);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.HELD);
        assertThat(waiting).isEmpty();
    }

    @Test
    void aNewTaskThatEndsTheOldOneKeepsItGoing() {
        ai.touched(CIRCUIT_ID, circuit);
        ai.taskStarted(TASK);
        TaskInfo next = new TaskInfo("task-2", CIRCUIT_ID, "otra");

        ai.touched(CIRCUIT_ID, circuit);
        ai.taskEnded(TASK);
        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
        ai.taskStarted(next);
        advanceSeconds(600);

        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
    }

    @Test
    void aCircuitTheUserLooksAtMeanwhileGoesOnAndDoesNotRunOnlyForTheAi() {
        ai.touched(CIRCUIT_ID, circuit);
        circuits.addReason(circuit, Reason.IN_VIEW);
        assertThat(circuits.runsOnlyForTheAi(circuit)).isFalse();

        advanceSeconds(61);

        assertThat(circuits.stateOf(circuit)).isEqualTo(CircuitState.RUNNING);
    }
}
