package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.MachineTestRun.ColumnResult;
import cl.almejo.vsim.core.machine.MachineTestRun.TestResult;
import cl.almejo.vsim.core.machine.MachineTestRun.TestSummary;
import cl.almejo.vsim.core.machine.MachineTestRun.Verdict;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * How a machine's tests did once «Comparar con» counts: the one place that says a column, a test or a machine's tests
 * pass or fail, for the test table, the machine's Properties, the machine tools of the AI and anything else. A column
 * where the compared component gave other than the machine is ✗ even when every expected value came out (agreed
 * 2026-12-07). A comparison that cannot run (the component is gone, has other pins, or its run failed) counts for
 * nothing here: the test is judged by the machine alone, and the table says why it did not compare.
 */
public final class MachineTestOutcomes {

    private static final Logger LOGGER = LoggerFactory.getLogger(MachineTestOutcomes.class);

    private MachineTestOutcomes() {
    }

    /**
     * One test's run on the machine and, when it compares with a component that could run, what the component gave.
     */
    public record Outcome(TestResult result, Optional<ComponentComparison.Reading> reading) {

        public Outcome {
            Objects.requireNonNull(result, "result");
            Objects.requireNonNull(reading, "reading");
        }

        /** The machine's run alone, as when the test compares with nothing. */
        public static Outcome ofMachine(TestResult result) {
            return new Outcome(result, Optional.empty());
        }

        /** The ids of the outputs where the compared component gave other than the machine in {@code column}. */
        public List<String> differences(int column) {
            if (reading.isEmpty() || column >= result.columns().size()) {
                return List.of();
            }
            ColumnResult found = result.columns().get(column);
            return found.outputs().keySet().stream().filter(pinId -> differs(column, pinId)).toList();
        }

        /** Whether the compared component gave other than the machine for output {@code pinId} in {@code column}. */
        public boolean differs(int column, String pinId) {
            if (reading.isEmpty() || column >= result.columns().size()) {
                return false;
            }
            Boolean machineValue = result.columns().get(column).outputs().get(pinId);
            return machineValue != null && !Optional.of(machineValue).equals(reading.get().value(column, pinId));
        }

        /** The column's verdict: the machine's against what is expected, ✗ as well where the component differs. */
        public Verdict verdict(int column) {
            ColumnResult found = result.columns().get(column);
            return differences(column).isEmpty() ? found.verdict() : Verdict.FAIL;
        }

        /** The test's verdict: FAIL when a column fails, PASS when some passes and none fails. */
        public Verdict verdict() {
            boolean passed = false;
            for (int column = 0; column < result.columns().size(); column++) {
                Verdict found = verdict(column);
                if (found == Verdict.FAIL) {
                    return Verdict.FAIL;
                }
                passed |= found == Verdict.PASS;
            }
            return passed ? Verdict.PASS : Verdict.NOTHING_EXPECTED;
        }
    }

    /**
     * Runs every test of {@code machine}, comparing the ones that choose a component of {@code document} that has the
     * machine's pins. Not on the EDT: a comparison runs a small simulation.
     */
    public static List<Outcome> runAll(ComponentTypeRegistry registry, CircuitDocument document,
                                       StateMachine machine) {
        List<TestResult> results = MachineTestRun.runAll(machine);
        return IntStream.range(0, results.size())
                .mapToObj(index -> new Outcome(results.get(index),
                        reading(registry, document, machine, machine.tests().get(index))))
                .toList();
    }

    /** Every test of {@code machine} judged by the machine alone: nothing is compared. Pure and quick: any thread. */
    public static List<Outcome> ofMachine(StateMachine machine) {
        return MachineTestRun.runAll(machine).stream().map(Outcome::ofMachine).toList();
    }

    /** How the tests of {@code outcomes} did: how many, and how many by verdict. */
    public static TestSummary summary(List<Outcome> outcomes) {
        long passing = outcomes.stream().filter(outcome -> outcome.verdict() == Verdict.PASS).count();
        long failing = outcomes.stream().filter(outcome -> outcome.verdict() == Verdict.FAIL).count();
        return new TestSummary(outcomes.size(), (int) passing, (int) failing,
                outcomes.size() - (int) passing - (int) failing);
    }

    private static Optional<ComponentComparison.Reading> reading(ComponentTypeRegistry registry,
                                                                  CircuitDocument document, StateMachine machine,
                                                                  MachineTest test) {
        Optional<ComponentDefinition> compared = test.compareWith().flatMap(document::definition);
        if (compared.isEmpty()) {
            return Optional.empty();
        }
        try {
            return ComponentComparison.prepare(registry, document, machine, compared.get())
                    .map(comparison -> comparison.run(test));
        } catch (IllegalArgumentException | IllegalStateException exception) {
            LOGGER.warn("Could not compare the test with {}", compared.get().id(), exception);
            return Optional.empty();
        }
    }
}
