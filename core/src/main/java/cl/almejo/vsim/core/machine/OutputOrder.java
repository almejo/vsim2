package cl.almejo.vsim.core.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Output assignments written as the student writes them: only the outputs at 1 ({@code Z=1}; an output not
 * written is 0, see {@link MachineEvaluator}), in the machine's pin order (a name that is not a pin after them).
 * The result of a change has its outputs on one side only (states or arrows), so leaving a 0 out never lets
 * another assignment show through.
 */
final class OutputOrder {

    private final List<String> names;

    OutputOrder(StateMachine machine) {
        List<String> ordered = new ArrayList<>(machine.outputNames());
        machine.outputNamesUsed().stream().filter(name -> !ordered.contains(name)).forEach(ordered::add);
        names = List.copyOf(ordered);
    }

    List<OutputAssignment> assignments(Map<String, Boolean> values) {
        List<OutputAssignment> assignments = new ArrayList<>();
        names.stream().filter(name -> values.getOrDefault(name, false))
                .forEach(name -> assignments.add(new OutputAssignment(name, true)));
        values.forEach((name, value) -> {
            if (value && !names.contains(name)) {
                assignments.add(new OutputAssignment(name, true));
            }
        });
        return assignments;
    }
}
