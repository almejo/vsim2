package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.machine.MachineConditions.ParsedCondition;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Which states stay where they are for some input, for lack of an arrow: what «⇄ Pasar a…» must keep as it was. */
final class StayingStates {

    private StayingStates() {
    }

    /**
     * Whether no arrow of {@code stateId} holds for some input, so the machine stays there: no «otherwise» arrow and
     * the conditions that read well do not cover every input (a bad condition never holds, as in the simulation).
     */
    static boolean staysForSomeInput(StateMachine machine, String stateId) {
        List<ParsedCondition> conditions = machine.transitionsFrom(stateId).stream()
                .map(transition -> MachineConditions.parse(transition.condition())).toList();
        if (conditions.stream().anyMatch(ParsedCondition::isOtherwise)) {
            return false;
        }
        List<ParsedCondition> readable = conditions.stream().filter(condition -> condition.expression().isPresent())
                .toList();
        Set<String> names = new LinkedHashSet<>();
        readable.forEach(condition -> names.addAll(condition.names()));
        if (names.size() > MachineLimits.MAXIMUM_INPUTS) {
            return true;
        }
        List<String> variables = List.copyOf(names);
        List<TruthTable> tables = readable.stream()
                .map(condition -> TruthTable.of(condition.expression().orElseThrow(), variables)).toList();
        return TruthTable.firstRowInNone(tables, variables.size()) >= 0;
    }
}
