package cl.almejo.vsim.automation.present;

import cl.almejo.vsim.automation.AutomationListener;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.TaskInfo;
import cl.almejo.vsim.automation.edit.EditOperation;
import cl.almejo.vsim.automation.edit.EditRequest;
import cl.almejo.vsim.automation.edit.EditService;
import cl.almejo.vsim.automation.edit.MachineChange;
import cl.almejo.vsim.automation.edit.TaskStage;
import cl.almejo.vsim.automation.edit.TaskStep;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Presentar» builds a state machine state by state like any other edit (hito 7): each step is first a ghost on the
 * machine's piece, «Siguiente» applies exactly it, and each step is one undo step.
 */
class MachinePresentationTest {

    private static final String DOCUMENT = "circuit-1";
    private static final DocumentId DOCUMENT_ID = new DocumentId(DOCUMENT);
    private static final List<TaskStage> PLAN = List.of(
            new TaskStage("Máquina", List.of("Creo la máquina", "Agrego S1", "Uno los estados")));

    private final FakePresentingHost host = new FakePresentingHost();
    private final List<AutomationListener> taskListeners = new CopyOnWriteArrayList<>();
    private final List<PresentationListener> listeners = new CopyOnWriteArrayList<>();
    private FakePresentingHost.Circuit circuit;
    private PresentationService service;
    private TaskInfo task;
    private int nextOperationId = 1;

    @BeforeEach
    void beginATaskInStepByStep() {
        circuit = host.open(DOCUMENT);
        EditService edits = new EditService(host, taskListeners, Duration.ofSeconds(5), Runnable::run);
        service = new PresentationService(host, edits, listeners, Runnable::run, Duration.ofSeconds(5));
        task = edits.beginTask(DOCUMENT_ID, "Detector", PLAN);
        service.taskBegun(task);
        host.present(DOCUMENT, new PresentationSettings(true, PresentationPace.STEP_BY_STEP, Duration.ofSeconds(1)));
    }

    @Test
    void eachStateIsAStepShownOnTheMachinesPieceAndUndoneAlone() {
        service.edit(step(0, new EditOperation.CreateMachine(Optional.of("m"), "Detector", 10, 10)));
        service.next(task.taskId());
        String piece = service.awaitStep(task.taskId(), Duration.ZERO).receipt().orElseThrow().aliases().get("m");

        PresentedEdit proposed = service.edit(step(1, new EditOperation.EditMachine("Detector",
                new MachineChange.AddState(Optional.empty(), "S1", 200, 0, Map.of(), false))));

        assertThat(proposed.proposed()).isTrue();
        assertThat(states()).isEqualTo(1);
        service.next(task.taskId());
        assertThat(service.awaitStep(task.taskId(), Duration.ZERO).status()).isEqualTo(StepStatus.APPLIED);
        assertThat(states()).isEqualTo(2);
        assertThat(proposed.receipt().changes().changed()).contains(piece);

        host.onEditor(() -> {
            circuit.history().undo();
            return null;
        });
        assertThat(states()).isEqualTo(1);
    }

    private int states() {
        return host.onEditor(() -> circuit.document().definitions().getFirst().machine()
                .map(StateMachine::states).orElseThrow().size());
    }

    private EditRequest step(int stepIndex, EditOperation... operations) {
        String text = PLAN.getFirst().steps().get(stepIndex);
        return new EditRequest(DOCUMENT_ID, host.onEditor(circuit::version), "op-" + nextOperationId++,
                Optional.of(new TaskStep(task.taskId(), PLAN.getFirst().title(), text, text, Optional.empty())),
                List.of(operations), false);
    }
}
