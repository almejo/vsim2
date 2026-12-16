package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineKindChange.StateSplit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * «⇄ Pasar a Moore» on one machine with outputs on arrows ({@link MachineKindChange#toMoore}): one copy of a state per
 * combination of moved outputs it can be entered with, and the arrows between the copies.
 */
final class MooreConversion {

    private static final String PRIME = "'";

    private final StateMachine machine;
    private final List<String> shifted;
    private final OutputOrder order;
    /** Per original state, its copies: the moved outputs' values → the copy's id, the original's first. */
    private final Map<String, Map<List<Boolean>, String>> copies = new LinkedHashMap<>();
    private final List<MachineState> states = new ArrayList<>();
    private final List<MachineTransition> transitions = new ArrayList<>();
    private final List<String> added = new ArrayList<>();
    private final SplitPlacement placement;

    private MooreConversion(StateMachine machine, List<String> shifted, StateReach reach) {
        this.machine = machine;
        this.shifted = shifted;
        this.order = new OutputOrder(machine);
        this.placement = new SplitPlacement(reach, machine.notes(), machine.texts());
    }

    /**
     * The change of {@code machine}, whose outputs {@code shifted} move into the states; a split's new state is placed
     * clear of the others as {@code reach} says. Each call works on lists of its own.
     */
    static KindChangePreview of(StateMachine machine, List<String> shifted, StateReach reach) {
        return new MooreConversion(machine, shifted, reach).convert();
    }

    /** Fills in the lists of the result, so it runs once per instance ({@link #of}). */
    private KindChangePreview convert() {
        machine.states().forEach(this::addCopies);
        machine.transitions().forEach(this::addArrowCopies);
        machine.states().stream().filter(state -> StayingStates.staysForSomeInput(machine, state.id()))
                .forEach(this::addStayArrows);
        placeCopies();
        List<StateSplit> splits = new ArrayList<>();
        copies.forEach((stateId, copiesByValues) -> {
            if (copiesByValues.size() > 1) {
                splits.add(new StateSplit(stateId, List.copyOf(copiesByValues.values())));
            }
        });
        StateMachine result = machine.withStates(states).withTransitions(transitions);
        return new KindChangePreview(Direction.TO_MOORE, machine, result, List.of(), splits, shifted, List.of(),
                added);
    }

    /**
     * The values of the moved outputs a state can be entered with, in order: the initial state's after a reset,
     * then each entering arrow's in model order, then its own when it stays for lack of an arrow. After a reset
     * the initial state shows what every arrow entering it gives when they all agree (so a Moore machine taken to
     * Mealy and back is the same machine, its initial state not split), else its own values.
     */
    private Set<List<Boolean>> entries(MachineState state) {
        Set<List<Boolean>> arrows = new LinkedHashSet<>();
        machine.transitions().stream().filter(transition -> transition.toId().equals(state.id()))
                .forEach(transition -> arrows.add(arrowValues(transition)));
        Set<List<Boolean>> entries = new LinkedHashSet<>();
        if (machine.initialStateId().filter(state.id()::equals).isPresent()) {
            entries.add(arrows.size() == 1 ? arrows.iterator().next() : ownValues(state));
        }
        entries.addAll(arrows);
        if (entries.isEmpty() || StayingStates.staysForSomeInput(machine, state.id())) {
            entries.add(ownValues(state));
        }
        return entries;
    }

    /** The moved outputs while in {@code state} with no arrow taken: its own Moore values, else 0. */
    private List<Boolean> ownValues(MachineState state) {
        return shiftedValues(OutputAssignment.valuesOf(state.outputs()));
    }

    /** The moved outputs while the arrow is taken: its own, else its source's Moore value, else 0. */
    private List<Boolean> arrowValues(MachineTransition transition) {
        Map<String, Boolean> values = OutputAssignment.valuesOf(
                machine.state(transition.fromId()).orElseThrow().outputs());
        values.putAll(OutputAssignment.valuesOf(transition.outputs()));
        return shiftedValues(values);
    }

    /** The values of the moved outputs in their order, 0 for one that {@code values} does not give. */
    private List<Boolean> shiftedValues(Map<String, Boolean> values) {
        return shifted.stream().map(output -> values.getOrDefault(output, false)).toList();
    }

    private void addCopies(MachineState state) {
        Map<List<Boolean>, String> copiesByValues = new LinkedHashMap<>();
        for (List<Boolean> values : entries(state)) {
            MachineState copy = copiesByValues.isEmpty() ? state : newCopy(state);
            states.add(copy.withOutputs(mooreOutputs(state, values)));
            copiesByValues.put(values, copy.id());
        }
        copies.put(state.id(), copiesByValues);
    }

    /**
     * A new state like {@code state}, named with one more prime than any copy so far; on the original's place
     * until {@link #placeCopies} finds it its own.
     */
    private MachineState newCopy(MachineState state) {
        Set<String> names = new HashSet<>();
        Set<String> ids = new HashSet<>();
        machine.states().forEach(each -> remember(each, names, ids));
        states.forEach(each -> remember(each, names, ids));
        String name = state.name() + PRIME;
        while (names.contains(name)) {
            name = name + PRIME;
        }
        return new MachineState(MachineIds.freeStateId(ids), name, state.position(), List.of(), state.color());
    }

    private static void remember(MachineState state, Set<String> names, Set<String> ids) {
        names.add(state.name());
        ids.add(state.id());
    }

    /**
     * Moves each split's new state, in order, from its original's place to a free one beside it, once every state
     * has its outputs (they make it bigger) and every arrow its ends (the copy faces the ones entering it).
     */
    private void placeCopies() {
        Set<String> unplaced = new HashSet<>();
        copies.values().forEach(copiesByValues -> copiesByValues.values().stream().skip(1).forEach(unplaced::add));
        copies.forEach((stateId, copiesByValues) -> copiesByValues.values().stream().skip(1)
                .forEach(copyId -> placeCopy(stateId, copyId, unplaced)));
    }

    /** Places {@code copyId}, a split of {@code stateId}, among the states not {@code unplaced} any more. */
    private void placeCopy(String stateId, String copyId, Set<String> unplaced) {
        int index = indexOf(copyId);
        MachineState copy = states.get(index);
        List<MachineState> placed = states.stream().filter(state -> !unplaced.contains(state.id())).toList();
        List<DiagramPoint> sources = transitions.stream()
                .filter(transition -> transition.toId().equals(copyId) && !transition.fromId().equals(copyId))
                .map(transition -> states.get(indexOf(transition.fromId())).position()).toList();
        states.set(index, copy.withPosition(placement.place(copy, states.get(indexOf(stateId)), placed,
                sources)));
        unplaced.remove(copyId);
    }

    private int indexOf(String stateId) {
        for (int index = 0; index < states.size(); index++) {
            if (states.get(index).id().equals(stateId)) {
                return index;
            }
        }
        throw new IllegalStateException("no state " + stateId);
    }

    /** The state's outputs that stay in states, and the moved ones with {@code values}, in pin order. */
    private List<OutputAssignment> mooreOutputs(MachineState state, List<Boolean> values) {
        Map<String, Boolean> outputs = new LinkedHashMap<>();
        state.outputs().stream().filter(assignment -> !shifted.contains(assignment.output()))
                .forEach(assignment -> outputs.put(assignment.output(), assignment.value()));
        for (int index = 0; index < shifted.size(); index++) {
            outputs.put(shifted.get(index), values.get(index));
        }
        return order.assignments(outputs);
    }

    /** The arrow once from every copy of its source, to the copy of its target that shows its outputs. */
    private void addArrowCopies(MachineTransition transition) {
        String target = copies.get(transition.toId()).get(arrowValues(transition));
        boolean first = true;
        for (String source : copies.get(transition.fromId()).values()) {
            String id = first ? transition.id() : MachineIds.freeTransitionId(allTransitionIds());
            transitions.add(new MachineTransition(id, source, target, transition.condition(), List.of(),
                    transition.loopSide()));
            first = false;
        }
    }

    /**
     * A state that stays for some input shows its own values after that edge: every copy entered with other
     * values gets an «otherwise» arrow to the copy with its own values (which simply stays).
     */
    private void addStayArrows(MachineState state) {
        List<Boolean> own = ownValues(state);
        String plainCopy = copies.get(state.id()).get(own);
        copies.get(state.id()).forEach((values, copyId) -> {
            if (!values.equals(own)) {
                addStayArrow(copyId, plainCopy);
            }
        });
    }

    private void addStayArrow(String from, String to) {
        String id = MachineIds.freeTransitionId(allTransitionIds());
        transitions.add(new MachineTransition(id, from, to, "", List.of()));
        added.add(id);
    }

    private Set<String> allTransitionIds() {
        Set<String> ids = MachineIds.transitionIds(machine.transitions());
        ids.addAll(MachineIds.transitionIds(transitions));
        return ids;
    }
}
