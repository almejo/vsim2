package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineKindChange.StateMerge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * «⇄ Pasar a Mealy» on one machine with outputs in states ({@link MachineKindChange#toMealy}): those outputs move to
 * the arrows, and then the states nobody can tell apart any more merge ({@link EquivalentStates}).
 */
final class MealyConversion {

    private final StateMachine machine;
    /** The outputs that move by one edge: those written only in states. */
    private final List<String> shifted;
    private final OutputOrder order;

    private MealyConversion(StateMachine machine, List<String> shifted) {
        this.machine = machine;
        this.shifted = shifted;
        this.order = new OutputOrder(machine);
    }

    /** The change of {@code machine}, whose outputs {@code shifted} move to the arrows. */
    static KindChangePreview of(StateMachine machine, List<String> shifted) {
        return new MealyConversion(machine, shifted).convert();
    }

    private KindChangePreview convert() {
        List<MachineTransition> transitions = new ArrayList<>();
        for (MachineTransition transition : machine.transitions()) {
            transitions.add(transition.withOutputs(mealyOutputs(transition)));
        }
        List<String> added = addStayLoops(transitions);
        StateMachine moved = machine.withStates(machine.states().stream()
                .map(state -> state.withOutputs(List.of())).toList()).withTransitions(transitions);
        List<StateMerge> merges = merges(moved);
        StateMachine result = merged(moved, merges);
        // a loop added to a state that then merged into another went with it
        List<String> kept = added.stream().filter(id -> result.transition(id).isPresent()).toList();
        return new KindChangePreview(Direction.TO_MEALY, machine, result, merges, List.of(), shifted,
                initialOutputsAtOne(), kept);
    }

    /**
     * A state with an output at 1 that stays for some input kept showing it; in Mealy it needs an «otherwise» loop
     * that gives it. Adds those loops to {@code transitions} and answers their ids.
     */
    private List<String> addStayLoops(List<MachineTransition> transitions) {
        List<String> added = new ArrayList<>();
        for (MachineState state : machine.states()) {
            if (state.outputs().stream().anyMatch(OutputAssignment::value)
                    && StayingStates.staysForSomeInput(machine, state.id())) {
                String id = MachineIds.freeTransitionId(MachineIds.transitionIds(transitions));
                MachineTransition loop = new MachineTransition(id, state.id(), state.id(), "", List.of());
                transitions.add(loop.withOutputs(mealyOutputs(loop)));
                added.add(id);
            }
        }
        return added;
    }

    /** The initial state's moved outputs at 1: a Mealy machine has no place to show them before the first edge. */
    private List<OutputAssignment> initialOutputsAtOne() {
        return machine.initialStateId().flatMap(machine::state)
                .map(initial -> initial.outputs().stream()
                        .filter(assignment -> assignment.value() && shifted.contains(assignment.output())).toList())
                .orElse(List.of());
    }

    /**
     * The outputs an arrow gives in the Mealy machine: the target's Moore value of each moved output (0 when it has
     * none), its own Mealy outputs, and the source's Moore value of an output that is also on arrows (unmoved).
     */
    private List<OutputAssignment> mealyOutputs(MachineTransition transition) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        machine.state(transition.fromId()).orElseThrow().outputs().stream()
                .filter(assignment -> !shifted.contains(assignment.output()))
                .forEach(assignment -> values.put(assignment.output(), assignment.value()));
        transition.outputs().forEach(assignment -> values.put(assignment.output(), assignment.value()));
        Map<String, Boolean> target = OutputAssignment.valuesOf(
                machine.state(transition.toId()).orElseThrow().outputs());
        shifted.forEach(output -> values.put(output, target.getOrDefault(output, false)));
        return order.assignments(values);
    }

    /** One merge per class of more than one equivalent state; the initial state, else the first one, is kept. */
    private static List<StateMerge> merges(StateMachine machine) {
        List<StateMerge> merges = new ArrayList<>();
        for (List<String> equivalent : EquivalentStates.classes(machine)) {
            if (equivalent.size() > 1) {
                String kept = machine.initialStateId().filter(equivalent::contains).orElse(equivalent.getFirst());
                merges.add(new StateMerge(kept, equivalent.stream().filter(id -> !id.equals(kept)).toList()));
            }
        }
        return merges;
    }

    /** {@code machine} without the merged states and their arrows; the arrows that entered them enter the kept one. */
    private static StateMachine merged(StateMachine machine, List<StateMerge> merges) {
        Map<String, String> keptFor = new HashMap<>();
        merges.forEach(merge -> merge.mergedStateIds().forEach(id -> keptFor.put(id, merge.keptStateId())));
        List<MachineState> states = machine.states().stream().filter(state -> !keptFor.containsKey(state.id()))
                .toList();
        List<MachineTransition> transitions = machine.transitions().stream()
                .filter(transition -> !keptFor.containsKey(transition.fromId()))
                .map(transition -> retargeted(transition, keptFor.getOrDefault(transition.toId(),
                        transition.toId())))
                .toList();
        return machine.withTransitions(transitions).withStates(states);
    }

    private static MachineTransition retargeted(MachineTransition transition, String toId) {
        return new MachineTransition(transition.id(), transition.fromId(), toId, transition.condition(),
                transition.outputs(), transition.loopSide());
    }
}
