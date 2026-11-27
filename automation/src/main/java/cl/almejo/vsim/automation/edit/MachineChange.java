package cl.almejo.vsim.automation.edit;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * One change of a «Máquina de estados»'s diagram by the AI (spec 2026-11-14 §2.5), carried by
 * {@link EditOperation.EditMachine}. A state is named by its id ({@code s1}), its name ({@code S1}) or
 * {@code new:<alias>} of an {@link AddState} earlier in the same call; an arrow by its id ({@code t3}) or
 * {@code new:<alias>} of an {@link AddArrow}. Positions are diagram units (a state is a circle of radius 40). Outputs
 * map an output's name to its value; a name that is not a pin yet becomes one, as when the user types it, and a name
 * read by a condition becomes an input.
 */
public sealed interface MachineChange {

    /** The change's name in messages to the AI: {@code AddState}, {@code SetArrow}, … */
    default String kind() {
        return getClass().getSimpleName();
    }

    /**
     * A new state {@code name} centred at ({@code x}, {@code y}) with its Moore {@code outputs}; {@code initial}: it
     * becomes the initial state (the first state of a machine without states is anyway).
     */
    record AddState(Optional<String> alias, String name, int x, int y, Map<String, Boolean> outputs,
                    boolean initial) implements MachineChange {
        public AddState {
            Objects.requireNonNull(alias, "alias");
            Objects.requireNonNull(name, "name");
            outputs = Map.copyOf(outputs);
        }
    }

    /**
     * Changes what is given of {@code state}: its {@code name} (its id, arrows and tests stay), its centre
     * ({@code x} and {@code y} together), its Moore {@code outputs} (all of them replaced; one left out gets no value
     * there) and, with {@code initial}, makes it the initial state.
     */
    record SetState(String state, Optional<String> name, OptionalInt x, OptionalInt y,
                    Optional<Map<String, Boolean>> outputs, boolean initial) implements MachineChange {
        public SetState {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(x, "x");
            Objects.requireNonNull(y, "y");
            outputs = Objects.requireNonNull(outputs, "outputs").map(Map::copyOf);
        }
    }

    /** Deletes {@code state} with every arrow that leaves or enters it. */
    record DeleteState(String state) implements MachineChange {
        public DeleteState {
            Objects.requireNonNull(state, "state");
        }
    }

    /**
     * A new arrow from {@code from} to {@code to} (the same state: a loop) taken when {@code condition} holds (empty:
     * «otherwise»), giving the Mealy {@code outputs} while it is the arrow the inputs select.
     */
    record AddArrow(Optional<String> alias, String from, String to, String condition,
                    Map<String, Boolean> outputs) implements MachineChange {
        public AddArrow {
            Objects.requireNonNull(alias, "alias");
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            Objects.requireNonNull(condition, "condition");
            outputs = Map.copyOf(outputs);
        }
    }

    /**
     * Changes what is given of {@code arrow}: its {@code condition} (empty: «otherwise») and its Mealy
     * {@code outputs} (all of them replaced).
     */
    record SetArrow(String arrow, Optional<String> condition, Optional<Map<String, Boolean>> outputs)
            implements MachineChange {
        public SetArrow {
            Objects.requireNonNull(arrow, "arrow");
            Objects.requireNonNull(condition, "condition");
            outputs = Objects.requireNonNull(outputs, "outputs").map(Map::copyOf);
        }
    }

    /** Deletes {@code arrow}. */
    record DeleteArrow(String arrow) implements MachineChange {
        public DeleteArrow {
            Objects.requireNonNull(arrow, "arrow");
        }
    }

    /**
     * A saved test called {@code name} (replacing the test of that name, else added last): one character per column
     * and pin, by pin name; {@code inputs} {@code 0}/{@code 1} (a pin left out is 0), {@code expected} {@code 0},
     * {@code 1} or {@code -} for «no importa» (left out: nothing expected), {@code reset} the {@code RST} row.
     */
    record SetTest(String name, Map<String, String> inputs, Map<String, String> expected, Optional<String> reset)
            implements MachineChange {
        public SetTest {
            Objects.requireNonNull(name, "name");
            inputs = Map.copyOf(inputs);
            expected = Map.copyOf(expected);
            Objects.requireNonNull(reset, "reset");
        }
    }

    /** Deletes the saved test {@code test} (its name or id). */
    record DeleteTest(String test) implements MachineChange {
        public DeleteTest {
            Objects.requireNonNull(test, "test");
        }
    }
}
