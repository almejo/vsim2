package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineKindChange.StateMerge;
import cl.almejo.vsim.core.machine.MachineKindChange.StateSplit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

import static cl.almejo.vsim.core.machine.MachineExamples.arrow;
import static cl.almejo.vsim.core.machine.MachineExamples.state;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Moore ⇄ Mealy. Every change is checked by simulating the machine before and after on every input sequence: an
 * output that changes kind moves by one edge (a Mealy output shows the value its Moore twin shows after the edge),
 * every other output keeps its timing.
 */
class MachineKindChangeTest {

    private static final int SEQUENCE_LENGTH = 5;
    /** Shorter for the random machines: two inputs make 4^4 sequences each. */
    private static final int RANDOM_SEQUENCE_LENGTH = 3;
    private static final OutputAssignment Z_OFF = new OutputAssignment("Z", false);
    private static final OutputAssignment Z_ON = new OutputAssignment("Z", true);

    /** The mockup's Mealy detector: {@code A -x/0-> B -x/1-> B}, any 0 back to {@code A} with 0. */
    private static StateMachine mealyDetector() {
        List<MachineState> states = List.of(state("a", "A", 0, List.of()), state("b", "B", 100, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "a", "a", "x'", List.of(Z_OFF)),
                new MachineTransition("t2", "a", "b", "x", List.of(Z_OFF)),
                new MachineTransition("t3", "b", "b", "x", List.of(Z_ON)),
                new MachineTransition("t4", "b", "a", "x'", List.of(Z_OFF)));
        return new StateMachine(states, transitions, Optional.of("a"), List.of("x"), List.of("Z"), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    @Test
    void theDetectorBecomesMealyWithS2MergedIntoS1AndXSlashZ1() {
        StateMachine detector = MachineExamples.twoOnesDetector();

        KindChangePreview preview = MachineKindChange.toMealy(detector);

        StateMachine mealy = preview.result();
        assertThat(mealy.states()).extracting(MachineState::name).containsExactly("S0", "S1");
        assertThat(mealy.states()).allSatisfy(each -> assertThat(each.outputs()).isEmpty());
        assertThat(preview.merges()).containsExactly(new StateMerge("s1", List.of("s2")));
        assertThat(preview.splits()).isEmpty();
        assertThat(preview.shiftedOutputs()).containsExactly("Z");
        assertThat(mealy.transitionsFrom("s1")).anySatisfy(loop -> {
            assertThat(loop.toId()).isEqualTo("s1");
            assertThat(loop.condition()).isEqualTo("x");
            assertThat(loop.outputs()).containsExactly(Z_ON);
        });
        assertThat(MachineKind.of(mealy).mealy()).isTrue();
        assertThat(MachineKind.of(mealy).moore()).isFalse();
        assertEquivalent(detector, preview, Direction.TO_MEALY);
    }

    @Test
    void eachDirectionMakesItsPreviewAndThePreviewSaysWhichItWas() {
        StateMachine detector = MachineExamples.twoOnesDetector();

        assertThat(Direction.TO_MEALY.preview(detector)).isEqualTo(MachineKindChange.toMealy(detector));
        assertThat(Direction.TO_MOORE.preview(detector)).isEqualTo(MachineKindChange.toMoore(detector));
        assertThat(MachineKindChange.toMealy(detector).direction()).isEqualTo(Direction.TO_MEALY);
        assertThat(MachineKindChange.toMoore(detector).direction()).as("also when nothing changes")
                .isEqualTo(Direction.TO_MOORE);
    }

    @Test
    void theDetectorBackToMooreBehavesLikeTheOriginalAgain() {
        StateMachine detector = MachineExamples.twoOnesDetector();

        KindChangePreview back = MachineKindChange.toMoore(MachineKindChange.toMealy(detector).result());

        assertThat(back.result().states()).hasSize(3);
        assertThat(back.splits()).containsExactly(new StateSplit("s1", List.of("s1", "s2")));
        assertThat(back.result().state("s2").orElseThrow().name()).isEqualTo("S1'");
        assertThat(sequenceOutputs(back.result())).isEqualTo(sequenceOutputs(detector));
    }

    @Test
    void theMealyDetectorBecomesMooreOneEdgeLater() {
        StateMachine mealy = mealyDetector();

        KindChangePreview preview = MachineKindChange.toMoore(mealy);

        StateMachine moore = preview.result();
        assertThat(moore.states()).extracting(MachineState::name).containsExactly("A", "B", "B'");
        assertThat(moore.state("b").orElseThrow().outputs()).as("an output at 0 is not written").isEmpty();
        assertThat(moore.states().get(2).outputs()).containsExactly(Z_ON);
        assertThat(moore.transitions()).allSatisfy(each -> assertThat(each.outputs()).isEmpty());
        assertThat(preview.merges()).isEmpty();
        assertThat(preview.shiftedOutputs()).containsExactly("Z");
        assertEquivalent(mealy, preview, Direction.TO_MOORE);
    }

    @Test
    void aSplitCopyIsPlacedNearItsStateWithoutCoveringAnother() {
        KindChangePreview preview = MachineKindChange.toMoore(mealyDetector());

        MachineState original = preview.result().state("b").orElseThrow();
        MachineState copy = preview.result().states().get(2);
        double distance = Math.hypot(copy.position().x() - original.position().x(),
                copy.position().y() - original.position().y());
        double contact = 2 * StateReach.LARGEST.of(copy) + MachineKindChange.STATE_GAP;
        assertThat(distance).isGreaterThanOrEqualTo(contact).isLessThan(400);
        for (MachineState other : preview.result().states()) {
            if (other != copy) {
                assertThat(Math.hypot(copy.position().x() - other.position().x(),
                        copy.position().y() - other.position().y())).isGreaterThanOrEqualTo(contact);
            }
        }
    }

    @Test
    void anInitialStateEnteredAlwaysWithTheSameOutputsTakesThemAtResetAndIsNotSplit() {
        // A is entered only by B's arrow, with Z=1: after a reset it shows Z=1 too, as it would after that arrow
        List<MachineState> states = List.of(state("a", "A", 0, List.of()), state("b", "B", 100, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "a", "b", "", List.of(Z_OFF)),
                new MachineTransition("t2", "b", "a", "", List.of(Z_ON)));
        StateMachine mealy = new StateMachine(states, transitions, Optional.of("a"), List.of("x"), List.of("Z"),
                false, false, StateMachine.EDGE_FALLING, List.of());

        KindChangePreview preview = MachineKindChange.toMoore(mealy);

        assertThat(preview.splits()).isEmpty();
        assertThat(preview.result().states()).extracting(MachineState::name).containsExactly("A", "B");
        assertThat(preview.result().state("a").orElseThrow().outputs()).contains(Z_ON);
        assertEquivalent(mealy, preview, Direction.TO_MOORE);
    }

    @Test
    void anInitialStateEnteredWithDifferentOutputsIsStillSplit() {
        // A is entered by its own loop with Z=0 and by B's arrow with Z=1
        List<MachineState> states = List.of(state("a", "A", 0, List.of()), state("b", "B", 100, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "a", "a", "x'", List.of(Z_OFF)),
                new MachineTransition("t2", "a", "b", "x", List.of(Z_OFF)),
                new MachineTransition("t3", "b", "a", "", List.of(Z_ON)));
        StateMachine mealy = new StateMachine(states, transitions, Optional.of("a"), List.of("x"), List.of("Z"),
                false, false, StateMachine.EDGE_FALLING, List.of());

        KindChangePreview preview = MachineKindChange.toMoore(mealy);

        assertThat(preview.splits()).extracting(StateSplit::originalStateId).containsExactly("a");
        assertThat(preview.result().initialStateId()).contains("a");
        assertEquivalent(mealy, preview, Direction.TO_MOORE);
    }

    @Test
    void bothDirectionsWriteOnlyTheOutputsAtOneAsTheStudentDoes() {
        StateMachine mealy = MachineKindChange.toMealy(MachineExamples.twoOnesDetector()).result();
        StateMachine moore = MachineKindChange.toMoore(mealyDetector()).result();

        assertThat(mealy.transitions()).allSatisfy(each -> assertThat(each.outputs()).doesNotContain(Z_OFF));
        assertThat(mealy.transitions()).anySatisfy(each -> assertThat(each.outputs()).isEmpty());
        assertThat(moore.states()).allSatisfy(each -> assertThat(each.outputs()).doesNotContain(Z_OFF));
        assertThat(moore.states()).anySatisfy(each -> assertThat(each.outputs()).isEmpty());
    }

    @Test
    void anOutputLeftUnwrittenIsZeroAsBeforeInAMixedMachine() {
        // Z=1 in A and Z=0 written on A's arrow: the arrow wins while it holds, so A with x shows 0
        List<MachineState> states = List.of(state("a", "A", 0, List.of(Z_ON)), state("b", "B", 100, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "a", "b", "x", List.of(Z_OFF)),
                new MachineTransition("t2", "b", "a", "", List.of(Z_ON)));
        StateMachine mixed = new StateMachine(states, transitions, Optional.of("a"), List.of("x"), List.of("Z"),
                false, false, StateMachine.EDGE_FALLING, List.of());

        KindChangePreview mealy = MachineKindChange.toMealy(mixed);
        KindChangePreview moore = MachineKindChange.toMoore(mixed);

        assertEquivalent(mixed, mealy, Direction.TO_MEALY);
        assertEquivalent(mixed, moore, Direction.TO_MOORE);
        assertThat(mealy.result().transitions()).allSatisfy(each -> assertThat(each.outputs()).doesNotContain(Z_OFF));
        assertThat(moore.result().states()).allSatisfy(each -> assertThat(each.outputs()).doesNotContain(Z_OFF));
    }

    @Test
    void aMachineAlreadyMealyStaysAsItIs() {
        StateMachine mealy = mealyDetector();

        KindChangePreview preview = MachineKindChange.toMealy(mealy);

        assertThat(preview.result()).isEqualTo(mealy);
        assertThat(preview.merges()).isEmpty();
        assertThat(preview.splits()).isEmpty();
        assertThat(preview.changes()).isFalse();
    }

    @Test
    void aMachineAlreadyMooreStaysAsItIs() {
        StateMachine detector = MachineExamples.twoOnesDetector();

        KindChangePreview preview = MachineKindChange.toMoore(detector);

        assertThat(preview.result()).isEqualTo(detector);
        assertThat(preview.changes()).isFalse();
    }

    /** Y only in states, Z only on arrows, W in a state and overridden on an arrow. */
    private static StateMachine mixedMachine() {
        OutputAssignment yOn = new OutputAssignment("Y", true);
        OutputAssignment wOn = new OutputAssignment("W", true);
        OutputAssignment wOff = new OutputAssignment("W", false);
        List<MachineState> states = List.of(
                state("a", "A", 0, List.of(yOn)),
                state("b", "B", 100, List.of(wOn)),
                state("c", "C", 200, List.of(yOn, wOn)));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "a", "b", "x", List.of(Z_ON)),
                new MachineTransition("t2", "a", "c", "", List.of()),
                new MachineTransition("t3", "b", "c", "x y", List.of(wOff, Z_ON)),
                new MachineTransition("t4", "b", "a", "", List.of()),
                new MachineTransition("t5", "c", "a", "y", List.of(Z_ON)),
                new MachineTransition("t6", "c", "c", "", List.of(wOff)));
        return new StateMachine(states, transitions, Optional.of("a"), List.of("x", "y"), List.of("Y", "Z", "W"),
                false, false, StateMachine.EDGE_FALLING, List.of());
    }

    @Test
    void aMixedMachineMovesOnlyItsMooreOnlyOutputsWhenBecomingMealy() {
        StateMachine mixed = mixedMachine();

        KindChangePreview preview = MachineKindChange.toMealy(mixed);

        assertThat(preview.shiftedOutputs()).containsExactly("Y");
        assertThat(MachineKind.of(preview.result()).moore()).isFalse();
        assertEquivalent(mixed, preview, Direction.TO_MEALY);
    }

    @Test
    void aMixedMachineMovesEveryOutputOnArrowsWhenBecomingMoore() {
        StateMachine mixed = mixedMachine();

        KindChangePreview preview = MachineKindChange.toMoore(mixed);

        assertThat(preview.shiftedOutputs()).containsExactly("Z", "W");
        assertThat(MachineKind.of(preview.result()).mealy()).isFalse();
        assertEquivalent(mixed, preview, Direction.TO_MOORE);
    }

    @Test
    void aStateThatStaysForSomeInputKeepsItsOutputInMealy() {
        // S1 has Z=1 and only an arrow for x: with x = 0 it stays, still showing Z=1
        List<MachineState> states = List.of(state("s0", "S0", 0, List.of()), state("s1", "S1", 100, List.of(Z_ON)));
        List<MachineTransition> transitions = List.of(arrow("t1", "s0", "s1", "x"), arrow("t2", "s1", "s0", "x"));
        StateMachine moore = new StateMachine(states, transitions, Optional.of("s0"), List.of("x"), List.of("Z"),
                false, false, StateMachine.EDGE_FALLING, List.of());

        KindChangePreview preview = MachineKindChange.toMealy(moore);

        assertThat(preview.addedTransitionIds()).hasSize(1);
        assertEquivalent(moore, preview, Direction.TO_MEALY);
    }

    @Test
    void aStateThatStaysForSomeInputGoesBackToItsPlainCopyInMoore() {
        // B is reached with Z=1 and has no arrow for x = 0: staying shows Z=0 after the next edge
        List<MachineState> states = List.of(state("a", "A", 0, List.of()), state("b", "B", 100, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "a", "b", "x", List.of(Z_ON)),
                new MachineTransition("t2", "b", "a", "x", List.of(Z_ON)));
        StateMachine mealy = new StateMachine(states, transitions, Optional.of("a"), List.of("x"), List.of("Z"),
                false, false, StateMachine.EDGE_FALLING, List.of());

        KindChangePreview preview = MachineKindChange.toMoore(mealy);

        assertThat(preview.addedTransitionIds()).isNotEmpty();
        assertEquivalent(mealy, preview, Direction.TO_MOORE);
    }

    @Test
    void theInitialStateCanBeAnyAndItsMooreOutputsAreNotedWhenBecomingMealy() {
        // initial S2 (Z=1) is not the first state; S3 is never reached
        List<MachineState> states = List.of(
                state("s0", "S0", 0, List.of(Z_OFF)),
                state("s1", "S1", 100, List.of(Z_OFF)),
                state("s2", "S2", 200, List.of(Z_ON)),
                state("s3", "S3", 300, List.of(Z_ON)));
        List<MachineTransition> transitions = List.of(
                arrow("t1", "s2", "s0", "x"), arrow("t2", "s0", "s1", "x"), arrow("t3", "s1", "s2", ""),
                arrow("t4", "s3", "s0", ""));
        StateMachine moore = new StateMachine(states, transitions, Optional.of("s2"), List.of("x"), List.of("Z"),
                false, false, StateMachine.EDGE_FALLING, List.of());

        KindChangePreview preview = MachineKindChange.toMealy(moore);

        assertThat(preview.initialStateOutputs()).containsExactly(Z_ON);
        assertThat(preview.result().initialStateId()).isPresent();
        assertEquivalent(moore, preview, Direction.TO_MEALY);
        assertEquivalent(preview.result(), MachineKindChange.toMoore(preview.result()), Direction.TO_MOORE);
    }

    @Test
    void notesTestsColoursAndPinsAreKept() {
        MachineTest test = MachineTest.empty("p1", "Prueba 1", 3);
        MachineNote note = new MachineNote("n1", new DiagramPoint(10, 300), 160, 120, StickyColor.YELLOW, "hola");
        StateMachine mealy = mealyDetector().withTests(List.of(test)).withNotes(List.of(note))
                .withState("b", each -> each.withColor(Optional.of(StateColor.GREEN)));

        StateMachine moore = MachineKindChange.toMoore(mealy).result();

        assertThat(moore.tests()).containsExactly(test);
        assertThat(moore.notes()).containsExactly(note);
        assertThat(moore.inputs()).isEqualTo(mealy.inputs());
        assertThat(moore.outputs()).isEqualTo(mealy.outputs());
        assertThat(moore.states().get(2).color()).contains(StateColor.GREEN);
        assertThat(MachineKindChange.toMealy(MachineExamples.twoOnesDetector().withTests(List.of(test))).result()
                .tests()).containsExactly(test);
    }

    @Test
    void randomMachinesKeepTheirBehaviourBothWays() {
        Random random = new Random(20261126);
        int reshaped = 0;
        for (int round = 0; round < 150; round++) {
            StateMachine machine = randomMachine(random);
            KindChangePreview mealy = MachineKindChange.toMealy(machine);
            KindChangePreview moore = MachineKindChange.toMoore(machine);
            assertEquivalent(machine, mealy, Direction.TO_MEALY, RANDOM_SEQUENCE_LENGTH);
            assertEquivalent(machine, moore, Direction.TO_MOORE, RANDOM_SEQUENCE_LENGTH);
            reshaped += mealy.merges().size() + moore.splits().size() + mealy.addedTransitionIds().size()
                    + moore.addedTransitionIds().size();
        }
        assertThat(reshaped).as("merges, splits and added arrows over the random machines").isGreaterThan(50);
    }

    private static final List<String> CONDITIONS = List.of("", "", "x", "x'", "y", "x y", "x + y'", "x ^ y", "y'");
    private static final List<String> OUTPUTS = List.of("Z", "W");

    private static StateMachine randomMachine(Random random) {
        int stateCount = 2 + random.nextInt(4);
        List<MachineState> states = new ArrayList<>();
        for (int index = 0; index < stateCount; index++) {
            states.add(state("s" + index, "S" + index, index * 100.0, randomOutputs(random)));
        }
        List<MachineTransition> transitions = new ArrayList<>();
        int arrows = 1 + random.nextInt(stateCount * 2);
        for (int index = 0; index < arrows; index++) {
            transitions.add(new MachineTransition("t" + index, "s" + random.nextInt(stateCount),
                    "s" + random.nextInt(stateCount), CONDITIONS.get(random.nextInt(CONDITIONS.size())),
                    randomOutputs(random)));
        }
        return new StateMachine(states, transitions, Optional.of("s" + random.nextInt(stateCount)),
                List.of("x", "y"), OUTPUTS, false, false, StateMachine.EDGE_FALLING, List.of());
    }

    private static List<OutputAssignment> randomOutputs(Random random) {
        List<OutputAssignment> outputs = new ArrayList<>();
        for (String output : OUTPUTS) {
            if (random.nextInt(3) == 0) {
                outputs.add(new OutputAssignment(output, random.nextBoolean()));
            }
        }
        return outputs;
    }

    /**
     * Runs {@code original} and the preview's result from their initial state on every input sequence. Toward Mealy
     * a shifted output shows at cycle k what the original shows at k + 1; toward Moore the result shows at k + 1 what
     * the original showed at k. Every other output is equal at every cycle.
     */
    private static void assertEquivalent(StateMachine original, KindChangePreview preview, Direction direction) {
        assertEquivalent(original, preview, direction, SEQUENCE_LENGTH);
    }

    private static void assertEquivalent(StateMachine original, KindChangePreview preview, Direction direction,
                                         int length) {
        Set<String> shifted = new HashSet<>(preview.shiftedOutputs());
        StateMachine early = direction == Direction.TO_MEALY ? preview.result() : original;
        StateMachine late = direction == Direction.TO_MEALY ? original : preview.result();
        for (List<Map<String, Boolean>> sequence : sequences(original.inputNames(), length + 1)) {
            List<Map<String, Boolean>> originalOutputs = run(original, sequence);
            List<Map<String, Boolean>> resultOutputs = run(preview.result(), sequence);
            List<Map<String, Boolean>> earlyOutputs = early == original ? originalOutputs : resultOutputs;
            List<Map<String, Boolean>> lateOutputs = late == original ? originalOutputs : resultOutputs;
            for (int cycle = 0; cycle < length; cycle++) {
                for (String output : original.outputNames()) {
                    if (shifted.contains(output)) {
                        assertThat(earlyOutputs.get(cycle).get(output)).as("%s at %d, inputs %s", output, cycle,
                                sequence).isEqualTo(lateOutputs.get(cycle + 1).get(output));
                    } else {
                        assertThat(resultOutputs.get(cycle).get(output)).as("%s at %d, inputs %s", output, cycle,
                                sequence).isEqualTo(originalOutputs.get(cycle).get(output));
                    }
                }
            }
        }
    }

    /** The outputs of every cycle of {@code machine} from its initial state with these inputs, one map per cycle. */
    private static List<Map<String, Boolean>> run(StateMachine machine, List<Map<String, Boolean>> sequence) {
        MachineEvaluator evaluator = MachineEvaluator.of(machine);
        String stateId = machine.initialStateId().orElseThrow();
        List<Map<String, Boolean>> outputs = new ArrayList<>();
        for (Map<String, Boolean> inputs : sequence) {
            MachineEvaluator.MachineStep step = evaluator.next(stateId, inputs).orElseThrow();
            outputs.add(step.outputs());
            stateId = step.nextStateId();
        }
        return outputs;
    }

    private static List<List<Map<String, Boolean>>> sequenceOutputs(StateMachine machine) {
        return sequences(machine.inputNames(), SEQUENCE_LENGTH).stream().map(sequence -> run(machine, sequence))
                .toList();
    }

    private static List<List<Map<String, Boolean>>> sequences(List<String> inputNames, int length) {
        int combinations = 1 << inputNames.size();
        List<List<Map<String, Boolean>>> result = new ArrayList<>();
        int total = (int) Math.pow(combinations, length);
        for (int number = 0; number < total; number++) {
            List<Map<String, Boolean>> sequence = new ArrayList<>();
            int rest = number;
            for (int cycle = 0; cycle < length; cycle++) {
                sequence.add(inputs(inputNames, rest % combinations));
                rest /= combinations;
            }
            result.add(sequence);
        }
        return result;
    }

    private static Map<String, Boolean> inputs(List<String> inputNames, int combination) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (int index = 0; index < inputNames.size(); index++) {
            values.put(inputNames.get(index), (combination >> index & 1) == 1);
        }
        return values;
    }
}
