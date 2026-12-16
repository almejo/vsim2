package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineKindChange.StateMerge;
import cl.almejo.vsim.core.machine.MachineKindChange.StateSplit;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static cl.almejo.vsim.core.machine.MachineExamples.state;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Moore ⇄ Mealy, what is written in the result: the ids, names and order of its states and arrows, also the new ones.
 * {@link MachineKindChangeTest} checks that the result behaves as the original; a machine with the same behaviour and
 * other ids or another order of arrows would pass there, and would be saved differently.
 */
class MachineKindChangeIdsTest {

    private static final OutputAssignment Y_ON = new OutputAssignment("Y", true);
    private static final OutputAssignment Z_ON = new OutputAssignment("Z", true);
    private static final OutputAssignment W_ON = new OutputAssignment("W", true);
    private static final OutputAssignment W_OFF = new OutputAssignment("W", false);

    /**
     * Y only in states, Z only on arrows, W in states and overridden on arrows; the pins in another order than the
     * outputs appear. A and C stay for some input, and the ids taken leave gaps: {@code s0}, {@code t1}, {@code t3}.
     */
    private static StateMachine mixedMachine() {
        List<MachineState> states = List.of(
                state("s1", "A", 0, List.of(Y_ON)),
                state("s2", "B", 300, List.of(W_ON)),
                state("s4", "C", 600, List.of(W_ON, Y_ON)));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t0", "s1", "s2", "x", List.of(Z_ON)),
                new MachineTransition("t2", "s2", "s4", "x y", List.of(W_OFF, Z_ON)),
                new MachineTransition("t4", "s2", "s1", "", List.of()),
                new MachineTransition("t5", "s4", "s4", "x", List.of(W_OFF), Optional.of(LoopSide.LEFT)),
                new MachineTransition("t6", "s4", "s1", "x' y", List.of(Z_ON)));
        return machine(states, transitions, "s1");
    }

    private static StateMachine machine(List<MachineState> states, List<MachineTransition> transitions,
                                        String initialStateId) {
        return new StateMachine(states, transitions, Optional.of(initialStateId), List.of("x", "y"),
                List.of("Z", "W", "Y"), false, false, StateMachine.EDGE_FALLING, List.of());
    }

    @Test
    void aMixedMachineToMealyKeepsItsIdsAndAddsItsOtherwiseLoopsAtTheEndWithTheFirstFreeIds() {
        KindChangePreview preview = MachineKindChange.toMealy(mixedMachine());

        assertThat(states(preview)).containsExactly(
                "s1 A: none",
                "s2 B: none",
                "s4 C: none");
        assertThat(arrows(preview)).containsExactly(
                "t0 s1->s2 x / Z=1",
                "t2 s2->s4 x y / Z=1 Y=1",
                "t4 s2->s1 else / W=1 Y=1",
                "t5 s4->s4 x / Y=1",
                "t6 s4->s1 x' y / Z=1 W=1 Y=1",
                "t1 s1->s1 else / Y=1",
                "t3 s4->s4 else / W=1 Y=1");
        assertThat(preview.addedTransitionIds()).containsExactly("t1", "t3");
        assertThat(preview.initialStateOutputs()).containsExactly(Y_ON);
    }

    @Test
    void aMixedMachineToMooreWritesEachCopyAfterItsStateAndEachArrowOncePerCopyOfItsSource() {
        KindChangePreview preview = MachineKindChange.toMoore(mixedMachine());

        assertThat(states(preview)).containsExactly(
                "s1 A: Y=1",
                "s0 A': W=1 Y=1",
                "s3 A'': Z=1 W=1 Y=1",
                "s2 B: Z=1",
                "s4 C: Z=1 Y=1",
                "s5 C': Y=1",
                "s6 C'': W=1 Y=1");
        assertThat(arrows(preview)).containsExactly(
                "t0 s1->s2 x / none",
                "t1 s0->s2 x / none",
                "t3 s3->s2 x / none",
                "t2 s2->s4 x y / none",
                "t4 s2->s0 else / none",
                "t5 s4->s5 x / none",
                "t7 s5->s5 x / none",
                "t8 s6->s5 x / none",
                "t6 s4->s3 x' y / none",
                "t9 s5->s3 x' y / none",
                "t10 s6->s3 x' y / none",
                "t11 s0->s1 else / none",
                "t12 s3->s1 else / none",
                "t13 s4->s6 else / none",
                "t14 s5->s6 else / none");
        assertThat(preview.splits()).containsExactly(new StateSplit("s1", List.of("s1", "s0", "s3")),
                new StateSplit("s4", List.of("s4", "s5", "s6")));
        assertThat(preview.addedTransitionIds()).containsExactly("t11", "t12", "t13", "t14");
        assertThat(preview.result().transition("t7").orElseThrow().loopSide()).as("the copy that is still a loop")
                .contains(LoopSide.LEFT);
    }

    @Test
    void theInitialStateIsTheOneKeptOfAMergeAndALoopAddedToAMergedStateGoesWithIt() {
        // A and B show Y and stay without x: each gets a loop, then B, the initial one, takes A in
        List<MachineState> states = List.of(state("s0", "A", 0, List.of(Y_ON)), state("s1", "B", 300, List.of(Y_ON)),
                state("s2", "C", 600, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "s0", "s2", "x", List.of()),
                new MachineTransition("t2", "s1", "s2", "x", List.of()),
                new MachineTransition("t3", "s2", "s0", "", List.of()));

        KindChangePreview preview = MachineKindChange.toMealy(machine(states, transitions, "s1"));

        assertThat(preview.merges()).containsExactly(new StateMerge("s1", List.of("s0")));
        assertThat(states(preview)).containsExactly(
                "s1 B: none",
                "s2 C: none");
        assertThat(arrows(preview)).containsExactly(
                "t2 s1->s2 x / none",
                "t3 s2->s1 else / Y=1",
                "t4 s1->s1 else / Y=1");
        assertThat(preview.addedTransitionIds()).containsExactly("t4");
    }

    @Test
    void aCopyTakesTheFirstNameWithMorePrimesThatNoStateHas() {
        // B is entered with Z=0 and Z=1, and B' is already the name of another state
        List<MachineState> states = List.of(state("s0", "B", 0, List.of()), state("s1", "B'", 300, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t0", "s0", "s1", "", List.of()),
                new MachineTransition("t1", "s1", "s0", "x", List.of(Z_ON)),
                new MachineTransition("t2", "s1", "s0", "", List.of()));

        KindChangePreview preview = MachineKindChange.toMoore(machine(states, transitions, "s0"));

        assertThat(states(preview)).containsExactly(
                "s0 B: none",
                "s2 B'': Z=1",
                "s1 B': none");
        assertThat(arrows(preview)).containsExactly(
                "t0 s0->s1 else / none",
                "t3 s2->s1 else / none",
                "t1 s1->s2 x / none",
                "t2 s1->s0 else / none");
    }

    /** The result's states in order, as «id name: outputs». */
    private static List<String> states(KindChangePreview preview) {
        return preview.result().states().stream()
                .map(state -> state.id() + " " + state.name() + ": " + written(state.outputs())).toList();
    }

    /** The result's arrows in order, as «id source-&gt;target condition / outputs» («else», the otherwise arrow). */
    private static List<String> arrows(KindChangePreview preview) {
        return preview.result().transitions().stream()
                .map(arrow -> arrow.id() + " " + arrow.fromId() + "->" + arrow.toId() + " "
                        + (arrow.isOtherwise() ? "else" : arrow.condition())
                        + " / " + written(arrow.outputs())).toList();
    }

    private static String written(List<OutputAssignment> outputs) {
        return outputs.isEmpty() ? "none" : outputs.stream()
                .map(assignment -> assignment.output() + "=" + (assignment.value() ? 1 : 0))
                .collect(Collectors.joining(" "));
    }
}
