package cl.almejo.vsim.automation.machine;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Runs tests of a circuit's machine for the AI with {@link MachineTestRun}, the code the test table and the
 * simulation share: pure, so it never touches the user's test mode, draft or simulation.
 */
public final class MachineTestRunner {

    /** The id a test the AI gives without saving it runs under (never written anywhere). */
    private static final String GIVEN_TEST_ID = "given";

    private MachineTestRunner() {
    }

    /**
     * The runs {@link cl.almejo.vsim.automation.AutomationApi#runMachineTest} asks for, on machine {@code reference}
     * of {@code document}.
     */
    public static MachineTestRuns run(ComponentTypeRegistry registry, CircuitDocument document, String reference, Optional<String> test,
                                      Optional<MachineTestRuns.Rows> rows) {
        ComponentDefinition definition = MachineReferences.requireMachine(document, reference);
        StateMachine machine = definition.machine().orElseThrow();
        List<MachineTestRuns.Run> runs = new ArrayList<>();
        if (rows.isPresent()) {
            MachineTest given = new MachineTest(GIVEN_TEST_ID, "", MachineTestText.columns(machine,
                    rows.get().inputs(), rows.get().expected(), rows.get().reset()));
            runs.add(run(machine, given, MachineTestOutcomes.Outcome.ofMachine(MachineTestRun.run(machine, given)),
                    Optional.empty()));
        } else {
            List<MachineTestOutcomes.Outcome> outcomes = MachineTestOutcomes.runAll(registry, document, machine);
            for (MachineTest saved : testsAsked(machine, test)) {
                runs.add(run(machine, saved, outcomes.get(machine.tests().indexOf(saved)),
                        Optional.of(saved.name())));
            }
        }
        return new MachineTestRuns(definition.name(), runs);
    }

    private static List<MachineTest> testsAsked(StateMachine machine, Optional<String> test) {
        if (test.isEmpty()) {
            return machine.tests();
        }
        return List.of(machine.tests().stream()
                .filter(saved -> saved.id().equals(test.get()) || saved.name().equals(test.get())).findFirst()
                .orElseThrow(() -> new AutomationException(AutomationError.INVALID_REFERENCE, "The machine has no "
                        + "test " + test.get() + "; its tests are " + machine.tests().stream().map(MachineTest::name)
                        .toList())));
    }

    private static MachineTestRuns.Run run(StateMachine machine, MachineTest test,
                                           MachineTestOutcomes.Outcome outcome, Optional<String> name) {
        MachineTestRun.TestResult result = outcome.result();
        List<MachineTestRuns.ComparedDifference> compared = new ArrayList<>();
        List<String> states = new ArrayList<>();
        Map<String, List<Boolean>> outputs = new LinkedHashMap<>();
        machine.outputs().forEach(pin -> outputs.put(pin.name(), new ArrayList<>()));
        List<MachineTestRuns.Mismatch> mismatches = new ArrayList<>();
        for (int column = 0; column < result.columns().size(); column++) {
            MachineTestRun.ColumnResult columnResult = result.columns().get(column);
            states.add(MachineReader.stateName(machine, columnResult.stateId()));
            for (MachinePin pin : machine.outputs()) {
                boolean actual = columnResult.outputs().getOrDefault(pin.id(), false);
                outputs.get(pin.name()).add(actual);
                LogicValue expected = test.columns().get(column).expected(pin.id());
                if (expected != LogicValue.DONT_CARE && (expected == LogicValue.ONE) != actual) {
                    mismatches.add(new MachineTestRuns.Mismatch(column, pin.name(),
                            expected == LogicValue.ONE ? 1 : 0, actual ? 1 : 0));
                }
            }
        }
        for (int column = 0; column < result.columns().size(); column++) {
            for (String pinId : outcome.differences(column)) {
                boolean actual = result.columns().get(column).outputs().get(pinId);
                String pinName = machine.outputs().stream().filter(pin -> pin.id().equals(pinId))
                        .map(MachinePin::name).findFirst().orElse(pinId);
                compared.add(new MachineTestRuns.ComparedDifference(column, pinName, actual ? 1 : 0,
                        outcome.reading().orElseThrow().value(column, pinId).map(value -> value ? "1" : "0")
                                .orElse("?")));
            }
        }
        Map<String, String> outputText = new LinkedHashMap<>();
        outputs.forEach((pinName, values) -> outputText.put(pinName, MachineTestText.bits(values)));
        Optional<String> finalState = result.columns().isEmpty() ? Optional.empty()
                : Optional.of(MachineReader.stateName(machine, result.columns().getLast().nextStateId()));
        return new MachineTestRuns.Run(name, outcome.verdict().name(), states, finalState, outputText, mismatches,
                result.stop().map(Enum::name), compared);
    }
}
