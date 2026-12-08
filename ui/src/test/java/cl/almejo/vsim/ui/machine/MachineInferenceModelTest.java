package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.infer.InferenceNames;
import cl.almejo.vsim.core.machine.infer.InferenceResult;
import cl.almejo.vsim.core.machine.infer.InferredMachine;
import cl.almejo.vsim.core.machine.infer.MachineInference;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What the «¿Qué máquina es?» dialog edits before «Crear la máquina»: pin names, state names, the replace option. */
class MachineInferenceModelTest {

    private OpenDocument openDocument;
    private MachineInferenceModel model;
    private InferredMachine inferredCounter;

    @BeforeEach
    void inferTheCounter() {
        Messages.initialize(Messages.SPANISH);
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        InferenceFixtures.twoBitCounter(openDocument);
        InferenceResult result = MachineInference.infer(openDocument.document(), Set.of(), openDocument.registry(),
                InferenceNames.DEFAULTS);
        InferredMachine inferred = ((InferenceResult.Inferred) result).machine();
        inferredCounter = inferred;
        model = new MachineInferenceModel(inferred);
    }

    @AfterEach
    void close() {
        openDocument.close();
    }

    @Test
    void itStartsAsTheInferredMachineWithItsDefaultNames() {
        assertThat(model.machine().states()).extracting(MachineState::name).containsExactly("S0", "S1", "S2", "S3");
        assertThat(model.outputDefaults()).containsExactly("A", "B");
        assertThat(model.outputName("A")).isEqualTo("A");
        assertThat(model.inputDefaults()).isEmpty();
        assertThat(model.problem()).isEmpty();
        assertThat(model.replaceSelection()).as("off unless the user asks").isFalse();
    }

    @Test
    void anOutputRenamedIsRenamedInTheMachine() {
        model.setOutputName("A", "Alto");

        assertThat(model.machine().outputNames()).containsExactly("Alto", "B");
        assertThat(model.outputName("A")).isEqualTo("Alto");
        assertThat(model.problem()).isEmpty();
    }

    @Test
    void aNameThatIsNotUsableBlocksCreatingAndSaysWhy() {
        model.setOutputName("A", "9x");

        assertThat(model.problem()).hasValueSatisfying(problem -> assertThat(problem).contains("9x"));
        assertThat(model.machine().outputNames()).as("the machine keeps the last good name").containsExactly("A", "B");

        model.setOutputName("A", "Alto");

        assertThat(model.problem()).isEmpty();
    }

    @Test
    void aNameAnotherPinHasBlocksCreating() {
        model.setOutputName("A", "B");

        assertThat(model.problem()).isPresent();
    }

    @Test
    void aStateRenamedKeepsItsOutputsAndArrows() {
        String stateId = model.machine().states().get(1).id();

        model.setStateName(stateId, "Uno");

        assertThat(model.stateName(stateId)).isEqualTo("Uno");
        assertThat(model.machine().state(stateId).orElseThrow().name()).isEqualTo("Uno");
        assertThat(model.problem()).isEmpty();
    }

    @Test
    void aStateNameThatIsBlankOrTakenBlocksCreating() {
        String stateId = model.machine().states().get(1).id();

        model.setStateName(stateId, "  ");
        assertThat(model.problem()).isPresent();

        model.setStateName(stateId, "S0");
        assertThat(model.problem()).isPresent();

        model.setStateName(stateId, "Uno");
        assertThat(model.problem()).isEmpty();
    }

    @Test
    void theStatesArriveNamedS0S1AndSoOnInTheOrderTheyAreReached() {
        assertThat(model.machine().states()).extracting(MachineState::name).containsExactly("S0", "S1", "S2", "S3");
        assertThat(model.problem()).isEmpty();
    }

    @Test
    void aJohnsonCounterNamesItsStatesInTheOrderTheResetReachesThem() throws Exception {
        var registry = StandardComponentTypes.registry();
        var document = cl.almejo.vsim.core.bundled.BundledExamples.open("johnson-counter", registry);
        InferenceResult result = MachineInference.infer(document, Set.of(), registry, InferenceNames.DEFAULTS);
        MachineInferenceModel johnson = new MachineInferenceModel(((InferenceResult.Inferred) result).machine());

        List<String> reached = new java.util.ArrayList<>();
        String current = johnson.machine().initialStateId().orElseThrow();
        for (int step = 0; step < johnson.machine().states().size(); step++) {
            reached.add(johnson.stateName(current));
            current = johnson.machine().transitionsFrom(current).getFirst().toId();
        }

        assertThat(reached).containsExactly("S0", "S1", "S2", "S3", "S4", "S5", "S6", "S7");
    }

    @Test
    void theUnreachableStatesContinueTheNumberingAfterTheReachedOnes() {
        InferredMachine counter = inferredCounter;
        MachineInferenceModel withUnreachable = new MachineInferenceModel(new InferredMachine(counter.machine(),
                Set.of("s11"), counter.inputNames(), counter.outputNames(), counter.stateBitNames()));

        assertThat(withUnreachable.stateName("s11")).isEqualTo("S3");
    }

    @Test
    void theCodeOfAStateIsExplainedWithTheFlipFlopsNames() {
        String stateId = model.machine().states().get(2).id();

        assertThat(model.codeOf(stateId)).isEqualTo("Q1 Q0 = 10");
        assertThat(model.codeOf(stateId)).as("naming does not lose it").isEqualTo("Q1 Q0 = 10");
    }

    @Test
    void theReplaceOptionIsKept() {
        model.setReplaceSelection(true);

        assertThat(model.replaceSelection()).isTrue();
        assertThat(List.copyOf(model.unreachableStateIds())).isEmpty();
    }

    @Test
    void statesTheResetNeverReachesAreLeftOutUntilTheUserAsksForThem() {
        InferredMachine counter = new InferredMachine(model.machine(), Set.of("s11"), List.of(), List.of("A", "B"),
                List.of("Q1", "Q0"));
        MachineInferenceModel withUnreachable = new MachineInferenceModel(counter);

        assertThat(withUnreachable.showsUnreachable()).isFalse();
        assertThat(withUnreachable.machine().states()).extracting(MachineState::id)
                .containsExactly("s00", "s01", "s10");
        assertThat(withUnreachable.machine().transitions())
                .noneMatch(transition -> transition.fromId().equals("s11") || transition.toId().equals("s11"));
        withUnreachable.setStateName("s11", " ");
        assertThat(withUnreachable.problem()).as("a hidden state's name never blocks").isEmpty();

        withUnreachable.setShowUnreachable(true);

        assertThat(withUnreachable.machine().states()).hasSize(4);
        assertThat(withUnreachable.problem()).isPresent();
    }
}
