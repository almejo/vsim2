package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.machine.StateMachine;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * A selection read as a state machine: the {@code machine} (states named by their code, {@code S01}; the all-zero
 * code initial, as the flip-flops start), the ids of its states no arrow leads to from the initial one (kept, drawn
 * dashed), the default names of its inputs and outputs before {@link InferenceNames} renamed them (what the editor
 * offers to rename), and the flip-flops' names in code order, the most significant first ({@code S10} is
 * {@code Q1 = 1, Q0 = 0}).
 */
public record InferredMachine(StateMachine machine, Set<String> unreachableStateIds, List<String> inputNames,
                              List<String> outputNames, List<String> stateBitNames) {

    public InferredMachine {
        Objects.requireNonNull(machine, "machine");
        unreachableStateIds = Set.copyOf(unreachableStateIds);
        inputNames = List.copyOf(inputNames);
        outputNames = List.copyOf(outputNames);
        stateBitNames = List.copyOf(stateBitNames);
    }
}
