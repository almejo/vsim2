package cl.almejo.vsim.automation.machine;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * How tests of a machine did when the AI ran them (hito 7): run on the machine as it is in the circuit, the way the
 * test table runs them, never in the user's test mode. {@code machine} is the machine's name.
 */
public record MachineTestRuns(String machine, List<Run> runs) {

    public MachineTestRuns {
        Objects.requireNonNull(machine, "machine");
        runs = List.copyOf(runs);
    }

    /**
     * One test's run: its name (empty for a test the AI gave without saving it), its {@code verdict} (PASS, FAIL,
     * NOTHING_EXPECTED), the state of each column and the one after the last edge, every output just before each edge
     * ({@link MachineTestText}'s strings), and each expected value that did not come out. {@code stop}: why it could
     * not run at all (NO_INITIAL_STATE). {@code comparedDifferences}: where the component the test compares with
     * («Comparar con») gave other than the machine; each makes its column fail, so the verdict is FAIL even when
     * every expected value came out.
     */
    public record Run(Optional<String> test, String verdict, List<String> states, Optional<String> finalState,
                      Map<String, String> outputs, List<Mismatch> mismatches, Optional<String> stop,
                      List<ComparedDifference> comparedDifferences) {
        public Run {
            Objects.requireNonNull(test, "test");
            Objects.requireNonNull(verdict, "verdict");
            states = List.copyOf(states);
            Objects.requireNonNull(finalState, "finalState");
            outputs = Map.copyOf(outputs);
            mismatches = List.copyOf(mismatches);
            Objects.requireNonNull(stop, "stop");
            comparedDifferences = List.copyOf(comparedDifferences);
        }
    }

    /**
     * Column {@code column} (from 0) expected {@code expected} of {@code output} and the machine gave {@code actual}.
     */
    public record Mismatch(int column, String output, int expected, int actual) {
    }

    /**
     * Column {@code column} (from 0): the machine gave {@code machine} on {@code output}, the component
     * {@code component}.
     */
    public record ComparedDifference(int column, String output, int machine, String component) {
    }

    /**
     * A test the AI gives to run without saving it, in {@link MachineTestText}'s strings: inputs and expected by pin
     * name, and the {@code RST} row.
     */
    public record Rows(Map<String, String> inputs, Map<String, String> expected, Optional<String> reset) {
        public Rows {
            inputs = Map.copyOf(inputs);
            expected = Map.copyOf(expected);
            Objects.requireNonNull(reset, "reset");
        }
    }
}
