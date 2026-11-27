package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.LogicValue;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One row of the transition table (step 3): the state (empty for a code no state has, «no se usa»), its code, the
 * input bits as {@code 0}/{@code 1} in the table's input order, the arrow taken (empty when the state stays for lack of
 * one, and for an unused code), the next state and its code (empty for an unused code), the excitation columns and the
 * outputs ({@link LogicValue#DONT_CARE} on an unused code).
 */
public record TransitionRow(Optional<String> stateId, String code, String inputs, Optional<String> transitionId,
                            Optional<String> nextStateId, Optional<String> nextCode, List<LogicValue> excitation,
                            List<LogicValue> outputs) {

    public TransitionRow {
        Objects.requireNonNull(stateId, "stateId");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(inputs, "inputs");
        Objects.requireNonNull(transitionId, "transitionId");
        Objects.requireNonNull(nextStateId, "nextStateId");
        Objects.requireNonNull(nextCode, "nextCode");
        excitation = List.copyOf(excitation);
        outputs = List.copyOf(outputs);
    }

    /** Whether no state has this row's code. */
    public boolean unused() {
        return stateId.isEmpty();
    }
}
