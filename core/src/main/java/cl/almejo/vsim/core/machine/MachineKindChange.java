package cl.almejo.vsim.core.machine;

import java.util.List;
import java.util.Objects;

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
        return new MealyConversion(machine, shifted).preview();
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
        return new MooreConversion(machine, kind.outputsOnArrows(), reach).preview();
    }

    private static KindChangePreview unchanged(Direction direction, StateMachine machine) {
        return new KindChangePreview(direction, machine, machine, List.of(), List.of(), List.of(), List.of(),
                List.of());
    }
}
