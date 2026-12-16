package cl.almejo.vsim.automation.machine;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.logic.Bit;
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
     * What {@link cl.almejo.vsim.automation.AutomationApi#runMachineTest} asks for, taken of the circuit: the machine's
     * name, the tests asked and, for saved ones, the tests ready to run with their comparisons.
     */
    public record Prepared(String machineName, StateMachine machine, List<MachineTest> asked,
                           Optional<MachineTestOutcomes.Prepared> saved) {

        /** The runs, with their comparisons: never on the EDT. */
        public MachineTestRuns run() {
            List<MachineTestRuns.Run> runs = new ArrayList<>();
            if (saved.isEmpty()) {
                MachineTest given = asked.getFirst();
                runs.add(MachineTestRunner.run(machine, given,
                        MachineTestOutcomes.Outcome.ofMachine(MachineTestRun.run(machine, given)), Optional.empty()));
            } else {
                List<MachineTestOutcomes.Outcome> outcomes = saved.get().run();
                for (MachineTest test : asked) {
                    runs.add(MachineTestRunner.run(machine, test, outcomes.get(machine.tests().indexOf(test)),
                            Optional.of(test.name())));
                }
            }
            return new MachineTestRuns(machineName, runs);
        }
    }

    /**
     * What the runs {@link cl.almejo.vsim.automation.AutomationApi#runMachineTest} asks for, on machine
     * {@code reference} of {@code document}, take of the circuit. Quick, on the thread that may read the circuit;
     * {@link Prepared#run} then runs them elsewhere.
     */
    public static Prepared prepare(ComponentTypeRegistry registry, CircuitDocument document, String reference,
                                   Optional<String> test, Optional<MachineTestRuns.Rows> rows) {
        ComponentDefinition definition = MachineReferences.requireMachine(document, reference);
        StateMachine machine = definition.machine().orElseThrow();
        if (rows.isPresent()) {
            MachineTest given = new MachineTest(GIVEN_TEST_ID, "", MachineTestText.columns(machine,
                    rows.get().inputs(), rows.get().expected(), rows.get().reset()));
            return new Prepared(definition.name(), machine, List.of(given), Optional.empty());
        }
        return new Prepared(definition.name(), machine, testsAsked(machine, test),
                Optional.of(MachineTestOutcomes.prepare(registry, document, machine)));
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

    static MachineTestRuns.Run run(StateMachine machine, MachineTest test,
                                   MachineTestOutcomes.Outcome outcome, Optional<String> name) {
        MachineTestRun.TestResult result = outcome.result();
        return new MachineTestRuns.Run(name, outcome.verdict().name(), statesOf(machine, result),
                finalStateOf(machine, result), outputTexts(machine, result), mismatchesOf(machine, test, result),
                result.stop().map(Enum::name), comparedDifferencesOf(machine, outcome));
    }

    private static List<String> statesOf(StateMachine machine, MachineTestRun.TestResult result) {
        return result.columns().stream()
                .map(columnResult -> MachineReader.stateName(machine, columnResult.stateId())).toList();
    }

    private static Optional<String> finalStateOf(StateMachine machine, MachineTestRun.TestResult result) {
        return result.columns().isEmpty() ? Optional.empty()
                : Optional.of(MachineReader.stateName(machine, result.columns().getLast().nextStateId()));
    }

    /** Per output pin name, the bits it had in each column. */
    private static Map<String, String> outputTexts(StateMachine machine, MachineTestRun.TestResult result) {
        Map<String, String> outputText = new LinkedHashMap<>();
        for (MachinePin pin : machine.outputs()) {
            List<Boolean> values = new ArrayList<>();
            for (MachineTestRun.ColumnResult columnResult : result.columns()) {
                values.add(columnResult.outputs().getOrDefault(pin.id(), false));
            }
            outputText.put(pin.name(), MachineTestText.bits(values));
        }
        return outputText;
    }

    private static List<MachineTestRuns.Mismatch> mismatchesOf(StateMachine machine, MachineTest test,
                                                               MachineTestRun.TestResult result) {
        List<MachineTestRuns.Mismatch> mismatches = new ArrayList<>();
        for (int column = 0; column < result.columns().size(); column++) {
            MachineTestRun.ColumnResult columnResult = result.columns().get(column);
            for (MachinePin pin : machine.outputs()) {
                boolean actual = columnResult.outputs().getOrDefault(pin.id(), false);
                LogicValue expected = test.columns().get(column).expected(pin.id());
                if (expected != LogicValue.DONT_CARE && (expected == LogicValue.ONE) != actual) {
                    mismatches.add(new MachineTestRuns.Mismatch(column, pin.name(),
                            Bit.number(expected == LogicValue.ONE), Bit.number(actual)));
                }
            }
        }
        return mismatches;
    }

    private static List<MachineTestRuns.ComparedDifference> comparedDifferencesOf(
            StateMachine machine, MachineTestOutcomes.Outcome outcome) {
        List<MachineTestRuns.ComparedDifference> compared = new ArrayList<>();
        List<MachineTestRun.ColumnResult> columns = outcome.result().columns();
        for (int column = 0; column < columns.size(); column++) {
            for (String pinId : outcome.differences(column)) {
                boolean actual = columns.get(column).outputs().get(pinId);
                compared.add(new MachineTestRuns.ComparedDifference(column, outputName(machine, pinId),
                        Bit.number(actual),
                        outcome.reading().orElseThrow().value(column, pinId).map(Bit::text).orElse("?")));
            }
        }
        return compared;
    }

    private static String outputName(StateMachine machine, String pinId) {
        return machine.outputs().stream().filter(pin -> pin.id().equals(pinId)).map(MachinePin::name).findFirst()
                .orElse(pinId);
    }
}
