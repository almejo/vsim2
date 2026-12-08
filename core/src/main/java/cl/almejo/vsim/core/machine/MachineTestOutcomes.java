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
 * nothing here: the test is judged by the machine alone; a run that failed says why in
 * {@link Outcome#comparisonFailure}.
 */
public final class MachineTestOutcomes {

    private static final Logger LOGGER = LoggerFactory.getLogger(MachineTestOutcomes.class);

    private MachineTestOutcomes() {
    }

    /**
     * One test's run on the machine and, when it compares with a component that could run, what the component gave.
     */
    public record Outcome(TestResult result, Optional<ComponentComparison.Reading> reading,
                          Optional<String> comparisonFailure) {

        public Outcome {
            Objects.requireNonNull(result, "result");
            Objects.requireNonNull(reading, "reading");
            Objects.requireNonNull(comparisonFailure, "comparisonFailure");
        }

        /** A run whose comparison, if any, did not fail. */
        public Outcome(TestResult result, Optional<ComponentComparison.Reading> reading) {
            this(result, reading, Optional.empty());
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
     * A machine's tests ready to run with their comparisons: what they read of the circuit is copied
     * ({@link ComparisonSnapshot}), so {@link #run} needs the circuit no more.
     */
    public record Prepared(ComparisonSnapshot snapshot, StateMachine machine) {

        public Prepared {
            Objects.requireNonNull(snapshot, "snapshot");
            Objects.requireNonNull(machine, "machine");
        }

        /**
         * Runs every test of the machine, comparing the ones that choose a component of the circuit that has the
         * machine's pins. Not on the EDT: a comparison runs a small simulation.
         */
        public List<Outcome> run() {
            List<TestResult> results = MachineTestRun.runAll(machine);
            return IntStream.range(0, results.size())
                    .mapToObj(index -> outcome(snapshot, machine, machine.tests().get(index), results.get(index)))
                    .toList();
        }
    }

    /**
     * {@code machine}'s tests ready to {@link Prepared#run run} with what they compare with in {@code document}.
     * Quick: it only copies the circuit's definitions, so it is done where the circuit may be read (the EDT), and the
     * run goes elsewhere.
     */
    public static Prepared prepare(ComponentTypeRegistry registry, CircuitDocument document, StateMachine machine) {
        return new Prepared(ComparisonSnapshot.of(registry, document), machine);
    }

    /** Every test of {@code machine} judged by the machine alone: nothing is compared. Pure and quick: any thread. */
    public static List<Outcome> ofMachine(StateMachine machine) {
        return MachineTestRun.runAll(machine).stream().map(Outcome::ofMachine).toList();
    }

    /** Why the first comparison of {@code outcomes} that failed while running could not compare; empty if none. */
    public static Optional<String> comparisonFailure(List<Outcome> outcomes) {
        return outcomes.stream().map(Outcome::comparisonFailure).flatMap(Optional::stream).findFirst();
    }

    /** What a failure says of itself, for a person: its message, or its kind when it has none. */
    public static String reasonOf(RuntimeException failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
    }

    /** How the tests of {@code outcomes} did: how many, and how many by verdict. */
    public static TestSummary summary(List<Outcome> outcomes) {
        long passing = outcomes.stream().filter(outcome -> outcome.verdict() == Verdict.PASS).count();
        long failing = outcomes.stream().filter(outcome -> outcome.verdict() == Verdict.FAIL).count();
        return new TestSummary(outcomes.size(), (int) passing, (int) failing,
                outcomes.size() - (int) passing - (int) failing);
    }

    /**
     * {@code test}'s run on the machine with what its compared component gave. A comparison that fails while it runs
     * (a broken nested definition, a part the registry does not know, and so on) never stops the others: the test is
     * judged by the machine alone and the outcome says why it could not compare.
     */
    private static Outcome outcome(ComparisonSnapshot snapshot, StateMachine machine, MachineTest test,
                                   TestResult result) {
        Optional<ComponentDefinition> compared = test.compareWith().flatMap(snapshot.document()::definition);
        if (compared.isEmpty()) {
            return Outcome.ofMachine(result);
        }
        try {
            return new Outcome(result, ComponentComparison.prepare(snapshot.registry(), snapshot.document(), machine,
                    compared.get()).map(comparison -> comparison.run(test)));
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not compare the test with {}", compared.get().id(), failure);
            return new Outcome(result, Optional.empty(), Optional.of(reasonOf(failure)));
        }
    }
}
