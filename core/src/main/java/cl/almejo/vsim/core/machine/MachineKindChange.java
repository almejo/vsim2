package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.machine.MachineConditions.ParsedCondition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * «⇄ Pasar a Mealy» and «⇄ Pasar a Moore» in the machine's properties (spec §1 «Moore ⇄ Mealy», mockup flow E): the
 * same machine with its outputs moved from the states to the arrows or back, and what the preview shows about it.
 * <p>
 * <b>To Mealy</b>, an output written only in states moves to the arrows that enter each state, so it shows while the
 * input arrives instead of after the edge: one edge earlier, which is why the initial state's own outputs have no
 * place left ({@link KindChangePreview#initialStateOutputs}). Then the states nobody can tell apart any more merge
 * ({@link EquivalentStates}): the detector's {@code S2} merges into {@code S1} with {@code x / Z=1}. <b>To Moore</b>,
 * an output written on arrows moves into the state they enter, one edge later; a state entered with different outputs
 * splits into one state per combination ({@code S1}, {@code S1'}…), placed beside it where it covers nothing
 * ({@link SplitPlacement}), and the arrows follow. The initial state shows after a reset what the arrows entering it
 * give when they all agree, so a Moore machine taken to Mealy and back is the same machine. Outputs are written as
 * the student writes them: only those at 1.
 * <p>
 * An output that already had the target kind keeps its timing: in a mixed machine, an output written both in a state
 * and on arrows is copied onto the state's leaving arrows (toward Mealy), which is exact. A state that «stays» for some
 * input (no arrow holds) gets the «otherwise» arrow that keeps its behaviour. Notes, texts, colours, pins and tests are
 * kept; the tests re-run on the result, and an expected output that now fails is the student's to see.
 */
public final class MachineKindChange {

    /**
     * The least room between a split's new state and any other state's drawing, in diagram units: the editor's paste
     * keeps the same (half a state's usual radius).
     */
    public static final double STATE_GAP = 20;
    private static final String PRIME = "'";
    private static final String STATE_ID_PREFIX = "s";
    private static final String TRANSITION_ID_PREFIX = "t";

    private MachineKindChange() {
    }

    /** Which way a change goes: «⇄ Pasar a Mealy» or «⇄ Pasar a Moore». */
    public enum Direction {
        TO_MEALY,
        TO_MOORE;

        /** What changing {@code machine} this way would do ({@link #toMealy} or {@link #toMoore}). */
        public KindChangePreview preview(StateMachine machine) {
            return preview(machine, StateReach.LARGEST);
        }

        /** As {@link #preview(StateMachine)}, a split's new state placed clear of the states as {@code reach} says. */
        public KindChangePreview preview(StateMachine machine, StateReach reach) {
            return this == TO_MEALY ? toMealy(machine) : toMoore(machine, reach);
        }
    }

    /** States of the original machine ({@code mergedStateIds}) that became {@code keptStateId}, which keeps its id. */
    public record StateMerge(String keptStateId, List<String> mergedStateIds) {

        public StateMerge {
            Objects.requireNonNull(keptStateId, "keptStateId");
            mergedStateIds = List.copyOf(mergedStateIds);
        }
    }

    /**
     * A state of the original machine that became several: {@code stateIds} are the result's states, the first one
     * the original's id (with its name), the others new ({@code S1'}, {@code S1''}…).
     */
    public record StateSplit(String originalStateId, List<String> stateIds) {

        public StateSplit {
            Objects.requireNonNull(originalStateId, "originalStateId");
            stateIds = List.copyOf(stateIds);
        }
    }

    /**
     * What the preview shows before Aceptar: the machine before and after; the merged and split states; the outputs
     * whose timing moves by one edge ({@code shiftedOutputs}, in pin order: earlier toward Mealy, later toward
     * Moore); the initial state's outputs at 1 that a Mealy machine cannot show before the first edge (toward Mealy
     * only); and the «otherwise» arrows added so a state that stayed for some input still does the same. The
     * {@code direction} is the way it was asked, also when nothing changes.
     */
    public record KindChangePreview(Direction direction, StateMachine original, StateMachine result,
                                    List<StateMerge> merges, List<StateSplit> splits, List<String> shiftedOutputs,
                                    List<OutputAssignment> initialStateOutputs, List<String> addedTransitionIds) {

        public KindChangePreview {
            Objects.requireNonNull(direction, "direction");
            Objects.requireNonNull(original, "original");
            Objects.requireNonNull(result, "result");
            merges = List.copyOf(merges);
            splits = List.copyOf(splits);
            shiftedOutputs = List.copyOf(shiftedOutputs);
            initialStateOutputs = List.copyOf(initialStateOutputs);
            addedTransitionIds = List.copyOf(addedTransitionIds);
        }

        /** Whether accepting changes the machine at all (a machine already of the asked kind does not change). */
        public boolean changes() {
            return !original.equals(result);
        }
    }

    /** The machine with its Moore outputs moved to its arrows; the same machine when it has none. */
    public static KindChangePreview toMealy(StateMachine machine) {
        Objects.requireNonNull(machine, "machine");
        MachineKind kind = MachineKind.of(machine);
        if (!kind.moore()) {
            return unchanged(Direction.TO_MEALY, machine);
        }
        List<String> shifted = kind.outputsInStates().stream()
                .filter(output -> !kind.outputsOnArrows().contains(output)).toList();
        OutputOrder order = new OutputOrder(machine);
        List<MachineTransition> transitions = new ArrayList<>();
        for (MachineTransition transition : machine.transitions()) {
            transitions.add(transition.withOutputs(mealyOutputs(machine, transition, shifted, order)));
        }
        List<String> added = addStayLoops(machine, transitions, shifted, order);
        StateMachine moved = machine.withStates(machine.states().stream()
                .map(state -> state.withOutputs(List.of())).toList()).withTransitions(transitions);
        List<StateMerge> merges = merges(moved);
        StateMachine result = merged(moved, merges);
        // a loop added to a state that then merged into another went with it
        List<String> kept = added.stream().filter(id -> result.transition(id).isPresent()).toList();
        return new KindChangePreview(Direction.TO_MEALY, machine, result, merges, List.of(), shifted,
                initialOutputsAtOne(machine, shifted), kept);
    }

    /**
     * A state with an output at 1 that stays for some input kept showing it; in Mealy it needs an «otherwise» loop
     * that gives it. Adds those loops to {@code transitions} and answers their ids.
     */
    private static List<String> addStayLoops(StateMachine machine, List<MachineTransition> transitions,
                                             List<String> shifted, OutputOrder order) {
        List<String> added = new ArrayList<>();
        for (MachineState state : machine.states()) {
            if (state.outputs().stream().anyMatch(OutputAssignment::value) && staysForSomeInput(machine, state.id())) {
                String id = freeId(TRANSITION_ID_PREFIX, transitionIds(transitions));
                MachineTransition loop = new MachineTransition(id, state.id(), state.id(), "", List.of());
                transitions.add(loop.withOutputs(mealyOutputs(machine, loop, shifted, order)));
                added.add(id);
            }
        }
        return added;
    }

    /** The initial state's moved outputs at 1: a Mealy machine has no place to show them before the first edge. */
    private static List<OutputAssignment> initialOutputsAtOne(StateMachine machine, List<String> shifted) {
        return machine.initialStateId().flatMap(machine::state)
                .map(initial -> initial.outputs().stream()
                        .filter(assignment -> assignment.value() && shifted.contains(assignment.output())).toList())
                .orElse(List.of());
    }

    /**
     * The outputs an arrow gives in the Mealy machine: the target's Moore value of each moved output (0 when it has
     * none), its own Mealy outputs, and the source's Moore value of an output that is also on arrows (unmoved).
     */
    private static List<OutputAssignment> mealyOutputs(StateMachine machine, MachineTransition transition,
                                                       List<String> shifted, OutputOrder order) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        machine.state(transition.fromId()).orElseThrow().outputs().stream()
                .filter(assignment -> !shifted.contains(assignment.output()))
                .forEach(assignment -> values.put(assignment.output(), assignment.value()));
        transition.outputs().forEach(assignment -> values.put(assignment.output(), assignment.value()));
        Map<String, Boolean> target = valuesOf(machine.state(transition.toId()).orElseThrow().outputs());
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

    /**
     * The machine with its Mealy outputs moved into its states; the same machine when it has none. A split's new
     * state is placed as if every state were drawn with the largest circle ({@link StateReach#LARGEST}).
     */
    public static KindChangePreview toMoore(StateMachine machine) {
        return toMoore(machine, StateReach.LARGEST);
    }

    /** As {@link #toMoore(StateMachine)}, a split's new state placed clear of every state as {@code reach} says. */
    public static KindChangePreview toMoore(StateMachine machine, StateReach reach) {
        Objects.requireNonNull(machine, "machine");
        Objects.requireNonNull(reach, "reach");
        MachineKind kind = MachineKind.of(machine);
        if (!kind.mealy()) {
            return unchanged(Direction.TO_MOORE, machine);
        }
        return new MooreSplitter(machine, kind.outputsOnArrows(), reach).preview();
    }

    /** Toward Moore: one copy of a state per combination of moved outputs it can be entered with. */
    private static final class MooreSplitter {

        private final StateMachine machine;
        private final List<String> shifted;
        private final OutputOrder order;
        /** Per original state, its copies: the moved outputs' values → the copy's id, the original's first. */
        private final Map<String, Map<List<Boolean>, String>> copies = new LinkedHashMap<>();
        private final List<MachineState> states = new ArrayList<>();
        private final List<MachineTransition> transitions = new ArrayList<>();
        private final List<String> added = new ArrayList<>();
        private final SplitPlacement placement;

        MooreSplitter(StateMachine machine, List<String> shifted, StateReach reach) {
            this.machine = machine;
            this.shifted = shifted;
            this.order = new OutputOrder(machine);
            this.placement = new SplitPlacement(reach, machine.notes(), machine.texts());
        }

        KindChangePreview preview() {
            machine.states().forEach(this::addCopies);
            machine.transitions().forEach(this::addArrowCopies);
            machine.states().stream().filter(state -> staysForSomeInput(machine, state.id()))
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
            if (entries.isEmpty() || staysForSomeInput(machine, state.id())) {
                entries.add(ownValues(state));
            }
            return entries;
        }

        /** The moved outputs while in {@code state} with no arrow taken: its own Moore values, else 0. */
        private List<Boolean> ownValues(MachineState state) {
            Map<String, Boolean> values = valuesOf(state.outputs());
            return shifted.stream().map(output -> values.getOrDefault(output, false)).toList();
        }

        /** The moved outputs while the arrow is taken: its own, else its source's Moore value, else 0. */
        private List<Boolean> arrowValues(MachineTransition transition) {
            Map<String, Boolean> values = valuesOf(machine.state(transition.fromId()).orElseThrow().outputs());
            values.putAll(valuesOf(transition.outputs()));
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
            return new MachineState(freeId(STATE_ID_PREFIX, ids), name, state.position(), List.of(), state.color());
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
                String id = first ? transition.id() : freeId(TRANSITION_ID_PREFIX, allTransitionIds());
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
            String id = freeId(TRANSITION_ID_PREFIX, allTransitionIds());
            transitions.add(new MachineTransition(id, from, to, "", List.of()));
            added.add(id);
        }

        private Set<String> allTransitionIds() {
            Set<String> ids = transitionIds(machine.transitions());
            ids.addAll(transitionIds(transitions));
            return ids;
        }
    }

    private static KindChangePreview unchanged(Direction direction, StateMachine machine) {
        return new KindChangePreview(direction, machine, machine, List.of(), List.of(), List.of(), List.of(),
                List.of());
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

    private static MachineTransition retargeted(MachineTransition transition, String toId) {
        return new MachineTransition(transition.id(), transition.fromId(), toId, transition.condition(),
                transition.outputs(), transition.loopSide());
    }

    private static Map<String, Boolean> valuesOf(List<OutputAssignment> assignments) {
        Map<String, Boolean> values = new HashMap<>();
        assignments.forEach(assignment -> values.put(assignment.output(), assignment.value()));
        return values;
    }

    private static Set<String> transitionIds(List<MachineTransition> transitions) {
        Set<String> ids = new HashSet<>();
        transitions.forEach(transition -> ids.add(transition.id()));
        return ids;
    }

    /** {@code prefix} followed by the smallest number not taken: {@code s3}, {@code t7}. */
    private static String freeId(String prefix, Set<String> taken) {
        int number = 0;
        while (taken.contains(prefix + number)) {
            number++;
        }
        return prefix + number;
    }

    /**
     * Output assignments written as the student writes them: only the outputs at 1 ({@code Z=1}; an output not
     * written is 0, see {@link MachineEvaluator}), in the machine's pin order (a name that is not a pin after them).
     * The result of a change has its outputs on one side only (states or arrows), so leaving a 0 out never lets
     * another assignment show through.
     */
    private static final class OutputOrder {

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
}
