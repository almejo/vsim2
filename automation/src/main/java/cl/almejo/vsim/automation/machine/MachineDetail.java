package cl.almejo.vsim.automation.machine;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One state machine of a circuit as the AI reads it (spec 2026-11-14 §2.5): its {@code id} and {@code name}, its
 * {@code kind} ({@link MachineReferences#kindName}), clock {@code edge}, input and output pins in pin order (besides
 * {@code CLK} and {@code RST}) and whether each side shows as a bus, the initial state's name, its states and arrows,
 * its saved tests with how each does, its problems, the ids of its pieces in the circuit and {@code underTest}: the
 * user is testing it («Modo prueba»), so the AI's edits and its conversion are refused until they leave.
 */
public record MachineDetail(String id, String name, String kind, String edge, List<String> inputs,
                            List<String> outputs, boolean inputsAsBus, boolean outputsAsBus,
                            Optional<String> initialState, List<StateDetail> states, List<ArrowDetail> arrows,
                            List<TestDetail> tests, List<ProblemDetail> problems, List<String> parts,
                            boolean underTest) {

    public MachineDetail {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        Objects.requireNonNull(initialState, "initialState");
        states = List.copyOf(states);
        arrows = List.copyOf(arrows);
        tests = List.copyOf(tests);
        problems = List.copyOf(problems);
        parts = List.copyOf(parts);
    }

    /** A state: its id, name, centre in diagram units and Moore outputs (name → 0 or 1). */
    public record StateDetail(String id, String name, double x, double y, Map<String, Integer> outputs) {
        public StateDetail {
            outputs = Map.copyOf(outputs);
        }
    }

    /**
     * An arrow: its id, the names of the states it joins, its condition as typed (empty: «otherwise») and its Mealy
     * outputs (name → 0 or 1).
     */
    public record ArrowDetail(String id, String from, String to, String condition, Map<String, Integer> outputs) {
        public ArrowDetail {
            outputs = Map.copyOf(outputs);
        }
    }

    /**
     * A saved test in {@link MachineTestText}'s strings, and its {@code verdict} on the machine as it is (PASS, FAIL,
     * NOTHING_EXPECTED).
     */
    public record TestDetail(String id, String name, int columns, Map<String, String> inputs,
                             Map<String, String> expected, Optional<String> reset, String verdict) {
        public TestDetail {
            inputs = Map.copyOf(inputs);
            expected = Map.copyOf(expected);
            Objects.requireNonNull(reset, "reset");
        }
    }

    /** A problem of the machine, as its row in Problemas says it: {@code MACHINE_<KIND>}, a warning or an error. */
    public record ProblemDetail(String kind, boolean warning, String message) {
    }
}
