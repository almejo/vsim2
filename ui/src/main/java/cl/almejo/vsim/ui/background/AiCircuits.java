package cl.almejo.vsim.ui.background;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.TaskInfo;
import cl.almejo.vsim.ui.app.Delay;
import cl.almejo.vsim.ui.app.OpenDocument;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Keeps the circuits the AI works on simulating while they are out of view ({@link Reason#AI}): during its whole task,
 * or until {@link #AFTER_LAST_CALL_MILLISECONDS} after its last call when it opened none. Apart from the robot on the
 * tabs, which goes much sooner. Told of a call before it is served, so the call finds the circuit running. EDT only.
 */
public final class AiCircuits {

    /** How long a circuit goes on after a call without a task: the user's choice (2026-12-24). */
    public static final int AFTER_LAST_CALL_MILLISECONDS = 60_000;
    /** How long a circuit waits after its task for the next one: a new task on it is told right after the old ends. */
    static final int BETWEEN_TASKS_MILLISECONDS = 1_000;

    /** One circuit the AI keeps running, for a task or until its time ends. */
    private static final class Work {
        private final DocumentId circuitId;
        private final Runnable takeBack;
        private Optional<TaskInfo> task = Optional.empty();
        private Runnable stopWaiting = () -> {
        };

        private Work(DocumentId circuitId, Runnable takeBack) {
            this.circuitId = circuitId;
            this.takeBack = takeBack;
        }
    }

    private final BackgroundCircuits circuits;
    private final Delay delay;
    private final Map<OpenDocument, Work> works = new HashMap<>();
    /** The running task of each circuit, by the circuit's id. */
    private final Map<DocumentId, TaskInfo> runningTasks = new HashMap<>();

    public AiCircuits(BackgroundCircuits circuits, Delay delay) {
        this.circuits = Objects.requireNonNull(circuits, "circuits");
        this.delay = Objects.requireNonNull(delay, "delay");
    }

    /** A call of the AI is about to read, edit, run or open a place of {@code circuit}. */
    public void touched(DocumentId circuitId, OpenDocument circuit) {
        Work work = works.computeIfAbsent(circuit,
                key -> new Work(circuitId.base(), circuits.addReason(key, Reason.AI)));
        work.stopWaiting.run();
        work.task = Optional.ofNullable(runningTasks.get(circuitId.base()));
        if (work.task.isEmpty()) {
            endAfter(AFTER_LAST_CALL_MILLISECONDS, circuit, work);
        }
    }

    public void taskStarted(TaskInfo task) {
        DocumentId circuitId = task.document().base();
        runningTasks.put(circuitId, task);
        // the call that began it touched the circuit already
        works.values().stream().filter(work -> work.circuitId.equals(circuitId)).forEach(work -> {
            work.stopWaiting.run();
            work.task = Optional.of(task);
        });
    }

    /** The task ended or was stopped: the circuits it worked on lose the AI's reason, unless a new one takes them. */
    public void taskEnded(TaskInfo task) {
        runningTasks.remove(task.document().base(), task);
        works.forEach((circuit, work) -> {
            if (work.task.map(TaskInfo::taskId).filter(task.taskId()::equals).isPresent()) {
                endAfter(BETWEEN_TASKS_MILLISECONDS, circuit, work);
            }
        });
    }

    private void endAfter(int milliseconds, OpenDocument circuit, Work work) {
        work.task = Optional.empty();
        work.stopWaiting = delay.after(milliseconds, () -> end(circuit));
    }

    private void end(OpenDocument circuit) {
        Work work = works.remove(circuit);
        if (work != null) {
            work.stopWaiting.run();
            work.takeBack.run();
        }
    }
}
