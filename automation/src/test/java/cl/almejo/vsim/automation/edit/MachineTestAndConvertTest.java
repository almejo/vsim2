package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.AutomationApi;
import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.edit.EditOperation.ConvertMachine;
import cl.almejo.vsim.automation.edit.EditOperation.CreateMachine;
import cl.almejo.vsim.automation.edit.EditOperation.EditMachine;
import cl.almejo.vsim.automation.edit.MachineChange.AddArrow;
import cl.almejo.vsim.automation.edit.MachineChange.AddState;
import cl.almejo.vsim.automation.edit.MachineChange.SetTest;
import cl.almejo.vsim.automation.machine.MachineTestRuns;
import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionCheck;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.core.machine.convert.MachineConversion;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The AI runs a machine's tests (saved or given) and converts a machine to a circuit with the assistant's options
 * (hito 7): the run changes nothing, the conversion is one undo step whose component does what the machine does, and
 * both respect the user's test mode.
 */
class MachineTestAndConvertTest {

    private static final String DOCUMENT = "circuit-1";
    private static final DocumentId DOCUMENT_ID = new DocumentId(DOCUMENT);

    private final FakeCircuitHost host = new FakeCircuitHost();
    private final AutomationApi api = new AutomationApi(host);
    private EditService service;
    private FakeCircuitHost.Circuit circuit;
    private int nextOperationId = 1;

    /** A Moore detector of two 1s in a row: S2 gives Z = 1. */
    @BeforeEach
    void aDetectorOfTwoOnes() {
        circuit = host.open(DOCUMENT);
        service = new EditService(host, new CopyOnWriteArrayList<>(), Duration.ofSeconds(5), Runnable::run);
        service.edit(request(new CreateMachine(Optional.of("m"), "Detector", 0, 0),
                change(new AddState(Optional.empty(), "S1", 200, 0, Map.of(), false)),
                change(new AddState(Optional.empty(), "S2", 400, 0, Map.of("Z", true), false)),
                change(new AddArrow(Optional.empty(), "S0", "S1", "x", Map.of())),
                change(new AddArrow(Optional.empty(), "S0", "S0", "", Map.of())),
                change(new AddArrow(Optional.empty(), "S1", "S2", "x", Map.of())),
                change(new AddArrow(Optional.empty(), "S1", "S0", "", Map.of())),
                change(new AddArrow(Optional.empty(), "S2", "S2", "x", Map.of())),
                change(new AddArrow(Optional.empty(), "S2", "S0", "", Map.of()))));
    }

    @Test
    void aSavedTestRunsAndSaysTheStateAndOutputsOfEveryColumn() {
        service.edit(request(change(new SetTest("Dos unos", Map.of("x", "0110110"), Map.of("Z", "0001001"),
                Optional.empty()))));

        MachineTestRuns runs = api.runMachineTest(DOCUMENT_ID, "Detector", Optional.of("Dos unos"), Optional.empty());

        assertThat(runs.runs()).singleElement().satisfies(run -> {
            assertThat(run.test()).contains("Dos unos");
            assertThat(run.verdict()).isEqualTo("PASS");
            assertThat(run.states()).containsExactly("S0", "S0", "S1", "S2", "S0", "S1", "S2");
            assertThat(run.finalState()).contains("S0");
            assertThat(run.outputs()).containsEntry("Z", "0001001");
            assertThat(run.mismatches()).isEmpty();
        });
    }

    @Test
    void aSavedTestWhoseComparedComponentDiffersFailsEvenWhenTheMachinePassesAndSaysWhere() {
        service.edit(request(change(new SetTest("Dos unos", Map.of("x", "0110110"), Map.of("Z", "0001001"),
                Optional.empty()))));
        service.edit(request(new CreateMachine(Optional.of("o"), "Otra", 0, 0),
                new EditMachine("Otra", new AddState(Optional.empty(), "S1", 200, 0, Map.of("Z", true), false)),
                new EditMachine("Otra", new AddArrow(Optional.empty(), "S0", "S1", "x", Map.of())),
                new EditMachine("Otra", new AddArrow(Optional.empty(), "S0", "S0", "", Map.of())),
                new EditMachine("Otra", new AddArrow(Optional.empty(), "S1", "S0", "", Map.of()))));
        ComponentDefinition detector = definitionNamed("Detector");
        StateMachine detectorMachine = detector.machine().orElseThrow();
        circuit.document().putDefinition(detector.withMachine(detectorMachine.withTests(detectorMachine.tests()
                .stream().map(saved -> saved.withCompareWith(Optional.of(definitionNamed("Otra").id()))).toList())));

        MachineTestRuns runs = api.runMachineTest(DOCUMENT_ID, "Detector", Optional.empty(), Optional.empty());

        assertThat(runs.runs()).singleElement().satisfies(run -> {
            assertThat(run.mismatches()).as("the machine's own columns pass").isEmpty();
            assertThat(run.verdict()).isEqualTo("FAIL");
            assertThat(run.comparedDifferences()).isNotEmpty();
        });
        assertThat(api.readMachine(DOCUMENT_ID, "Detector").tests()).singleElement()
                .satisfies(test -> assertThat(test.verdict()).isEqualTo("FAIL"));
    }

    @Test
    void theComparedDifferencesNameTheColumnTheOutputAndBothValues() {
        service.edit(request(change(new SetTest("Dos unos", Map.of("x", "0110110"), Map.of("Z", "0001001"),
                Optional.empty()))));
        service.edit(request(new CreateMachine(Optional.of("o"), "Otra", 0, 0),
                new EditMachine("Otra", new AddState(Optional.empty(), "S1", 200, 0, Map.of("Z", true), false)),
                new EditMachine("Otra", new AddArrow(Optional.empty(), "S0", "S1", "x", Map.of())),
                new EditMachine("Otra", new AddArrow(Optional.empty(), "S0", "S0", "", Map.of())),
                new EditMachine("Otra", new AddArrow(Optional.empty(), "S1", "S0", "", Map.of()))));
        compareDetectorWith("Otra");

        MachineTestRuns runs = api.runMachineTest(DOCUMENT_ID, "Detector", Optional.empty(), Optional.empty());

        assertThat(runs.runs()).singleElement().satisfies(run -> assertThat(run.comparedDifferences())
                .containsExactly(
                new MachineTestRuns.ComparedDifference(2, "Z", 0, "1"),
                new MachineTestRuns.ComparedDifference(3, "Z", 1, "0"),
                new MachineTestRuns.ComparedDifference(5, "Z", 0, "1"),
                new MachineTestRuns.ComparedDifference(6, "Z", 1, "0")));
    }

    @Test
    void aComparedOutputWithNoValueSaysQuestionMarkForTheComponent() {
        service.edit(request(change(new SetTest("Dos unos", Map.of("x", "0110110"), Map.of("Z", "0001001"),
                Optional.empty()))));
        service.edit(request(new ConvertMachine(Optional.of("c"), "Detector", "Detector · circuito", 40, 10,
                StateEncoding.GRAY, FlipFlopKind.D, GeneratorOptions.DEFAULTS)));
        ComponentDefinition converted = definitionNamed("Detector · circuito");
        CircuitFragment body = converted.body();
        List<Component> onlyThePins = body.components().stream().filter(component ->
                component.typeId().equals(InterfacePins.INPUT_PIN)
                        || component.typeId().equals(InterfacePins.OUTPUT_PIN)).toList();
        circuit.document().putDefinition(converted.withBody(new CircuitFragment(onlyThePins, List.of(),
                body.labels(), body.definitions(), body.frames(), body.stickyNotes())));
        compareDetectorWith("Detector · circuito");

        MachineTestRuns runs = api.runMachineTest(DOCUMENT_ID, "Detector", Optional.empty(), Optional.empty());

        assertThat(runs.runs()).singleElement().satisfies(run -> {
            assertThat(run.comparedDifferences()).isNotEmpty();
            assertThat(run.comparedDifferences()).extracting(MachineTestRuns.ComparedDifference::component)
                    .containsOnly("?");
            assertThat(run.comparedDifferences()).extracting(MachineTestRuns.ComparedDifference::column)
                    .containsExactly(0, 1, 2, 3, 4, 5, 6);
        });
    }

    private void compareDetectorWith(String componentName) {
        ComponentDefinition detector = definitionNamed("Detector");
        StateMachine detectorMachine = detector.machine().orElseThrow();
        circuit.document().putDefinition(detector.withMachine(detectorMachine.withTests(detectorMachine.tests()
                .stream().map(saved -> saved.withCompareWith(Optional.of(definitionNamed(componentName).id())))
                .toList())));
    }

    /**
     * The comparisons of the machine tools run small simulations: never on the editor thread (the window would freeze),
     * only the copy of what they read is taken there. A part inside the compared circuit records where it ran.
     */
    @Test
    void theMachineToolsRunTheirComparisonsAwayFromTheEditorThread() {
        service.edit(request(change(new SetTest("Dos unos", Map.of("x", "0110110"), Map.of("Z", "0001001"),
                Optional.empty()))));
        service.edit(request(new ConvertMachine(Optional.of("c"), "Detector", "Detector · circuito", 40, 10,
                StateEncoding.GRAY, FlipFlopKind.D, GeneratorOptions.DEFAULTS)));
        List<Boolean> ranOnEditorThread = new CopyOnWriteArrayList<>();
        circuit.registry().register(new ComponentType("test-recorder", ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("A", 0, 1)), List.of(), parameters -> new Behavior() {
                    @Override
                    public void initialize(BehaviorContext context) {
                        ranOnEditorThread.add(host.onEditorThread());
                    }

                    @Override
                    public void inputChanged(BehaviorContext context, int pinIndex) {
                        ranOnEditorThread.add(host.onEditorThread());
                    }
                }));
        ComponentDefinition converted = definitionNamed("Detector · circuito");
        CircuitFragment body = converted.body();
        List<Component> withRecorder = new ArrayList<>(body.components());
        withRecorder.add(new Component(new ElementId("recorder"), "test-recorder", new GridPoint(200, 200),
                Rotation.R0, Map.of(), ""));
        circuit.document().putDefinition(converted.withBody(new CircuitFragment(withRecorder, body.wires(),
                body.labels(), body.definitions(), body.frames(), body.stickyNotes())));
        ComponentDefinition detector = definitionNamed("Detector");
        StateMachine detectorMachine = detector.machine().orElseThrow();
        circuit.document().putDefinition(detector.withMachine(detectorMachine.withTests(detectorMachine.tests()
                .stream().map(saved -> saved.withCompareWith(Optional.of(converted.id()))).toList())));

        assertThat(api.runMachineTest(DOCUMENT_ID, "Detector", Optional.empty(), Optional.empty()).runs())
                .singleElement().satisfies(run -> assertThat(run.verdict()).isEqualTo("PASS"));
        assertThat(api.readMachine(DOCUMENT_ID, "Detector").tests()).singleElement()
                .satisfies(test -> assertThat(test.verdict()).isEqualTo("PASS"));

        assertThat(ranOnEditorThread).as("the compared circuit ran").isNotEmpty().containsOnly(false);
    }

    @Test
    void aGivenTestThatFailsNamesTheColumnAndIsNotSaved() {
        long versionBefore = circuit.version().value();

        MachineTestRuns runs = api.runMachineTest(DOCUMENT_ID, "Detector", Optional.empty(),
                Optional.of(new MachineTestRuns.Rows(Map.of("x", "011"), Map.of("Z", "001"), Optional.empty())));

        assertThat(runs.runs()).singleElement().satisfies(run -> {
            assertThat(run.test()).isEmpty();
            assertThat(run.verdict()).isEqualTo("FAIL");
            assertThat(run.mismatches()).containsExactly(new MachineTestRuns.Mismatch(2, "Z", 1, 0));
        });
        assertThat(circuit.version().value()).isEqualTo(versionBefore);
        assertThat(machine().tests()).isEmpty();
    }

    @Test
    void aMachineIsConvertedToAComponentWithItsPinsThatDoesWhatItDoes() {
        EditReceipt receipt = service.edit(request(new ConvertMachine(Optional.of("c"), "Detector",
                "Detector · circuito", 40, 10, StateEncoding.GRAY, FlipFlopKind.D, GeneratorOptions.DEFAULTS)));

        ComponentDefinition machineDefinition = definitionNamed("Detector");
        ComponentDefinition converted = definitionNamed("Detector · circuito");
        assertThat(converted.isMachine()).isFalse();
        assertThat(converted.pinout()).extracting(pin -> pin.spec().name())
                .isEqualTo(machineDefinition.pinout().stream().map(DefinitionPin::spec)
                        .map(spec -> spec.name()).toList());
        String piece = receipt.aliases().get("c");
        assertThat(circuit.document().component(new ElementId(piece)).orElseThrow().position())
                .isEqualTo(new GridPoint(40, 10));
        ConversionCheck check = MachineConversion.verify(machine(),
                DefinitionBundle.of(converted, circuit.document()::definition), StandardComponentTypes.registry());
        assertThat(check.evaluated()).isTrue();
        assertThat(check.mismatch()).isEmpty();
        assertThat(receipt.warnings()).singleElement().asString()
                .contains("VSim checked", "does what the machine does", "3 states", "RST", "power-on");

        circuit.history().undo();
        assertThat(circuit.document().definitions()).extracting(ComponentDefinition::name)
                .containsExactly("Detector");
    }

    @Test
    void oneFlipFlopPerStateWithNandGatesIsBuiltWithNandsAndNoStaleWarning() {
        EditReceipt receipt = service.edit(request(new ConvertMachine(Optional.of("c"), "Detector",
                "Detector · NAND", 40, 10, StateEncoding.ONE_HOT, FlipFlopKind.D,
                new GeneratorOptions(GeneratorOptions.GateStyle.NAND_ONLY, GeneratorOptions.DEFAULTS.form(), true))));

        assertThat(receipt.warnings()).noneMatch(warning -> warning.contains("no state")
                || warning.contains("AND / OR / NOT"));
        assertThat(definitionNamed("Detector · NAND").body().components()).extracting(component -> component.typeId())
                .doesNotContain(StandardComponentTypes.OR);
    }

    @Test
    void aMachineTheUserIsTestingIsNotConverted() {
        circuit.startTesting(definitionNamed("Detector").id());

        assertThatThrownBy(() -> service.edit(request(new ConvertMachine(Optional.empty(), "Detector", "Copia", 40,
                10, StateEncoding.ONE_HOT, FlipFlopKind.D, GeneratorOptions.DEFAULTS))))
                .isInstanceOfSatisfying(AutomationException.class, refusal -> {
                    assertThat(refusal.error()).isEqualTo(AutomationError.NOT_ALLOWED);
                    assertThat(refusal.getMessage()).contains("testing");
                });
        assertThat(circuit.document().definitions()).hasSize(1);
    }

    @Test
    void aMachineWithErrorsIsNotConvertedAndTheErrorsAreSaid() {
        service.edit(request(change(new AddArrow(Optional.empty(), "S0", "S2", "", Map.of()))));

        assertThatThrownBy(() -> service.edit(request(new ConvertMachine(Optional.empty(), "Detector", "Copia", 40,
                10, StateEncoding.BINARY, FlipFlopKind.JK, GeneratorOptions.DEFAULTS))))
                .isInstanceOfSatisfying(AutomationException.class, refusal -> {
                    assertThat(refusal.error()).isEqualTo(AutomationError.NOT_ALLOWED);
                    assertThat(refusal.getMessage()).contains("errors", "S0");
                });
    }

    private StateMachine machine() {
        return definitionNamed("Detector").machine().orElseThrow();
    }

    private ComponentDefinition definitionNamed(String name) {
        return circuit.document().definitions().stream().filter(definition -> definition.name().equals(name))
                .findFirst().orElseThrow();
    }

    private static EditOperation change(MachineChange change) {
        return new EditMachine("Detector", change);
    }

    private EditRequest request(EditOperation... operations) {
        return new EditRequest(DOCUMENT_ID, circuit.version(), "op-" + nextOperationId++, Optional.empty(),
                List.of(operations), false);
    }
}
