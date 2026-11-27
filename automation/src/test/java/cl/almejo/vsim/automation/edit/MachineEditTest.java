package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.AutomationApi;
import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.edit.EditOperation.CreateMachine;
import cl.almejo.vsim.automation.edit.EditOperation.EditMachine;
import cl.almejo.vsim.automation.edit.MachineChange.AddArrow;
import cl.almejo.vsim.automation.edit.MachineChange.AddState;
import cl.almejo.vsim.automation.edit.MachineChange.DeleteArrow;
import cl.almejo.vsim.automation.edit.MachineChange.DeleteState;
import cl.almejo.vsim.automation.edit.MachineChange.SetArrow;
import cl.almejo.vsim.automation.edit.MachineChange.SetState;
import cl.almejo.vsim.automation.edit.MachineChange.SetTest;
import cl.almejo.vsim.automation.machine.MachineDetail;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The AI reads and edits state machines (spec 2026-11-14 §2.5, hito 7): a machine is created and built state by
 * state, each call one undo step, everything it cannot draw refused with nothing changed, and nothing touched while
 * the user tests the machine.
 */
class MachineEditTest {

    private static final String DOCUMENT = "circuit-1";

    private final FakeCircuitHost host = new FakeCircuitHost();
    private EditService service;
    private FakeCircuitHost.Circuit circuit;
    private int nextOperationId = 1;

    @BeforeEach
    void openACircuit() {
        circuit = host.open(DOCUMENT);
        service = new EditService(host, new CopyOnWriteArrayList<>(), Duration.ofSeconds(5), Runnable::run);
    }

    @Test
    void aMachineIsCreatedAndBuiltStateByStateInOneUndoStep() {
        EditReceipt receipt = service.edit(request(
                new CreateMachine(Optional.of("m"), "Detector", 10, 10),
                change("new:m", new AddState(Optional.of("one"), "S1", 200, 0, Map.of("Z", true), false)),
                change("new:m", new AddArrow(Optional.of("go"), "S0", "new:one", "x", Map.of())),
                change("new:m", new AddArrow(Optional.empty(), "new:one", "S0", "", Map.of()))));

        ComponentDefinition definition = onlyDefinition();
        StateMachine machine = definition.machine().orElseThrow();
        assertThat(definition.name()).isEqualTo("Detector");
        assertThat(machine.states()).extracting(MachineState::name).containsExactly("S0", "S1");
        assertThat(machine.initialStateId()).contains("s0");
        assertThat(machine.inputNames()).containsExactly("x");
        assertThat(machine.outputNames()).containsExactly("Z");
        assertThat(machine.transitions()).hasSize(2);
        assertThat(receipt.aliases()).containsEntry("one", "s1").containsEntry("go", "t1");
        String piece = receipt.aliases().get("m");
        assertThat(circuit.document().component(new ElementId(piece))).isPresent();
        assertThat(receipt.components()).singleElement().satisfies(created -> {
            assertThat(created.definitionId()).isEqualTo(definition.id());
            assertThat(created.instanceId()).contains(piece);
        });

        circuit.history().undo();
        assertThat(circuit.document().definitions()).isEmpty();
        assertThat(circuit.document().elements()).isEmpty();
    }

    @Test
    void statesAndArrowsAreRenamedDeletedAndChangedByIdOrName() {
        service.edit(request(new CreateMachine(Optional.of("m"), "Semáforo", 0, 0),
                change("new:m", new AddState(Optional.empty(), "Verde", 200, 0, Map.of(), false)),
                change("new:m", new AddArrow(Optional.empty(), "S0", "Verde", "go", Map.of())),
                change("new:m", new AddArrow(Optional.empty(), "Verde", "S0", "", Map.of()))));

        service.edit(request(change("Semáforo", rename("S0", "Rojo")),
                change("Semáforo", new SetState("verde", Optional.empty(), OptionalInt.of(300), OptionalInt.of(40),
                        Optional.empty(), true)),
                change("Semáforo", new SetArrow("t1", Optional.of("go'"), Optional.empty())),
                change("Semáforo", new SetState("Rojo", Optional.empty(), OptionalInt.empty(), OptionalInt.empty(),
                        Optional.of(Map.of("stop", true)), false)),
                change("Semáforo", new SetArrow("t2", Optional.empty(), Optional.of(Map.of("bell", true)))),
                change("Semáforo", new DeleteArrow("t2"))));

        StateMachine machine = onlyDefinition().machine().orElseThrow();
        assertThat(machine.states()).extracting(MachineState::name).containsExactly("Rojo", "Verde");
        assertThat(machine.state("s1").orElseThrow().position()).isEqualTo(new DiagramPoint(300, 40));
        assertThat(machine.initialStateId()).contains("s1");
        assertThat(machine.transitions()).singleElement().satisfies(arrow ->
                assertThat(arrow.condition()).isEqualTo("go'"));
        assertThat(machine.state("s0").orElseThrow().outputs()).singleElement()
                .satisfies(output -> assertThat(output.output()).isEqualTo("stop"));

        service.edit(request(change("Semáforo", new DeleteState("Verde"))));
        StateMachine after = onlyDefinition().machine().orElseThrow();
        assertThat(after.states()).extracting(MachineState::name).containsExactly("Rojo");
        assertThat(after.transitions()).isEmpty();
        assertThat(after.initialStateId()).isEmpty();
    }

    @Test
    void aConditionThatCannotBeReadIsRefusedAndNothingChanges() {
        service.edit(request(new CreateMachine(Optional.of("m"), "M", 0, 0)));
        long versionBefore = circuit.version().value();

        AutomationException refusal = refused(change("M", new AddArrow(Optional.empty(), "S0", "S0", "x +", Map.of())));

        assertThat(refusal.error()).isEqualTo(AutomationError.INVALID_PARAMETER);
        assertThat(refusal.getMessage()).contains("cannot be read");
        assertThat(circuit.version().value()).isEqualTo(versionBefore);
        assertThat(onlyDefinition().machine().orElseThrow().transitions()).isEmpty();
    }

    @Test
    void anUnknownStateIsRefusedNamingTheMachinesStates() {
        service.edit(request(new CreateMachine(Optional.of("m"), "M", 0, 0)));

        AutomationException refusal = refused(change("M", rename("S9", "Otro")));

        assertThat(refusal.error()).isEqualTo(AutomationError.INVALID_REFERENCE);
        assertThat(refusal.getMessage()).contains("S9", "[S0]");
    }

    @Test
    void aMachineTheUserIsTestingIsNotEditedNotEvenToValidate() {
        service.edit(request(new CreateMachine(Optional.of("m"), "M", 0, 0)));
        circuit.startTesting(onlyDefinition().id());
        StateMachine before = onlyDefinition().machine().orElseThrow();

        EditOperation rename = change("M", rename("S0", "Inicio"));
        AutomationException refusal = refused(rename);
        assertThatThrownBy(() -> service.edit(validateOnly(rename))).isInstanceOf(AutomationException.class);

        assertThat(refusal.error()).isEqualTo(AutomationError.NOT_ALLOWED);
        assertThat(refusal.getMessage()).contains("testing", "M");
        assertThat(onlyDefinition().machine().orElseThrow()).isEqualTo(before);
    }

    @Test
    void validateOnlyChangesNothing() {
        service.edit(request(new CreateMachine(Optional.of("m"), "M", 0, 0)));
        long versionBefore = circuit.version().value();

        EditReceipt receipt = service.edit(validateOnly(change("M",
                new AddState(Optional.empty(), "S1", 100, 0, Map.of(), false))));

        assertThat(receipt.applied()).isFalse();
        assertThat(circuit.version().value()).isEqualTo(versionBefore);
        assertThat(onlyDefinition().machine().orElseThrow().states()).hasSize(1);
    }

    @Test
    void anEditOfTheDiagramMarksTheMachinesPieceAsChanged() {
        EditReceipt created = service.edit(request(new CreateMachine(Optional.of("m"), "M", 0, 0)));

        EditReceipt receipt = service.edit(request(change("M",
                new AddState(Optional.empty(), "S1", 100, 0, Map.of(), false))));

        assertThat(receipt.changes().changed()).contains(created.aliases().get("m"));
    }

    @Test
    void theAiReadsTheMachineWholeWithItsTestsAndProblems() {
        service.edit(request(new CreateMachine(Optional.of("m"), "Detector", 0, 0),
                change("new:m", new AddState(Optional.empty(), "S1", 200, 0, Map.of("Z", true), false)),
                change("new:m", new AddArrow(Optional.empty(), "S0", "S1", "x", Map.of())),
                change("new:m", new AddArrow(Optional.empty(), "S1", "S0", "", Map.of())),
                change("new:m", new SetTest("Uno", Map.of("x", "100"), Map.of("Z", "010"), Optional.empty()))));
        circuit.startTesting(onlyDefinition().id());

        MachineDetail detail = new AutomationApi(host).readMachine(new DocumentId(DOCUMENT), "detector");

        assertThat(detail.name()).isEqualTo("Detector");
        assertThat(detail.kind()).isEqualTo("MOORE");
        assertThat(detail.inputs()).containsExactly("x");
        assertThat(detail.outputs()).containsExactly("Z");
        assertThat(detail.initialState()).contains("S0");
        assertThat(detail.states()).extracting(MachineDetail.StateDetail::name).containsExactly("S0", "S1");
        assertThat(detail.arrows()).extracting(MachineDetail.ArrowDetail::from).containsExactly("S0", "S1");
        assertThat(detail.tests()).singleElement().satisfies(test -> {
            assertThat(test.inputs()).containsEntry("x", "100");
            assertThat(test.expected()).containsEntry("Z", "010");
            assertThat(test.verdict()).isEqualTo("PASS");
        });
        assertThat(detail.problems()).isNotEmpty().allMatch(MachineDetail.ProblemDetail::warning);
        assertThat(detail.parts()).hasSize(1);
        assertThat(detail.underTest()).isTrue();
    }

    private ComponentDefinition onlyDefinition() {
        assertThat(circuit.document().definitions()).hasSize(1);
        return circuit.document().definitions().getFirst();
    }

    private static MachineChange rename(String state, String name) {
        return new SetState(state, Optional.of(name), OptionalInt.empty(), OptionalInt.empty(), Optional.empty(),
                false);
    }

    private static EditOperation change(String machine, MachineChange change) {
        return new EditMachine(machine, change);
    }

    private AutomationException refused(EditOperation operation) {
        AutomationException[] caught = new AutomationException[1];
        assertThatThrownBy(() -> service.edit(request(operation)))
                .isInstanceOfSatisfying(AutomationException.class, refusal -> caught[0] = refusal);
        return caught[0];
    }

    private EditRequest request(EditOperation... operations) {
        return new EditRequest(new DocumentId(DOCUMENT), circuit.version(), "op-" + nextOperationId++,
                Optional.empty(), List.of(operations), false);
    }

    private EditRequest validateOnly(EditOperation... operations) {
        return new EditRequest(new DocumentId(DOCUMENT), circuit.version(), "op-" + nextOperationId++,
                Optional.empty(), List.of(operations), true);
    }
}
