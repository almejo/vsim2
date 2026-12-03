package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineKindChange.StateSplit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Where «⇄ Pasar a Moore» puts the new state of a split: on a free spot next to the original, clear of every state
 * (as far as each one's drawing reaches), the gap the editor keeps, and the notes, facing the arrows that enter it.
 */
class MachineKindChangePlacementTest {

    private static final OutputAssignment R_ON = new OutputAssignment("R", true);
    private static final OutputAssignment V_ON = new OutputAssignment("V", true);
    private static final OutputAssignment A_ON = new OutputAssignment("A", true);
    /** A state drawn larger than usual (a long name, outputs below it). */
    private static final StateReach WIDE = state -> 70;

    /**
     * The hand test's Semáforo in Mealy, with one more arrow so Rojo is entered with different outputs and splits:
     * Rojo (0, 0), Verde (260, 0), Amarillo (130, 200), and its note.
     */
    private static StateMachine semaforoWithASplit() {
        List<MachineState> states = List.of(
                new MachineState("rojo", "Rojo", new DiagramPoint(0, 0), List.of()),
                new MachineState("verde", "Verde", new DiagramPoint(260, 0), List.of()),
                new MachineState("amarillo", "Amarillo", new DiagramPoint(130, 200), List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "rojo", "verde", "", List.of(V_ON)),
                new MachineTransition("t2", "verde", "amarillo", "x", List.of(A_ON)),
                new MachineTransition("t3", "amarillo", "rojo", "", List.of(R_ON)),
                new MachineTransition("t4", "verde", "rojo", "x'", List.of()));
        MachineNote note = new MachineNote("n1", new DiagramPoint(340, 120), 230, 100, StickyColor.YELLOW, "nota");
        return new StateMachine(states, transitions, Optional.of("rojo"), List.of("x"), List.of("R", "A", "V"),
                false, false, StateMachine.EDGE_FALLING, List.of()).withNotes(List.of(note));
    }

    /** Three states side by side, each entered by two arrows with different outputs: every one splits. */
    private static StateMachine threeSplits() {
        OutputAssignment zOn = new OutputAssignment("Z", true);
        List<MachineState> states = List.of(
                new MachineState("a", "A", new DiagramPoint(0, 0), List.of()),
                new MachineState("b", "B", new DiagramPoint(160, 0), List.of()),
                new MachineState("c", "C", new DiagramPoint(320, 0), List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "a", "b", "x", List.of(zOn)),
                new MachineTransition("t2", "a", "c", "x'", List.of()),
                new MachineTransition("t3", "b", "c", "x", List.of(zOn)),
                new MachineTransition("t4", "b", "a", "x'", List.of()),
                new MachineTransition("t5", "c", "a", "x", List.of(zOn)),
                new MachineTransition("t6", "c", "b", "x'", List.of()));
        return new StateMachine(states, transitions, Optional.of("a"), List.of("x"), List.of("Z"), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    @Test
    void theSplitRojoLandsClearOfEveryStateAndTheNote() {
        KindChangePreview preview = MachineKindChange.toMoore(semaforoWithASplit(), StateReach.LARGEST);

        assertThat(preview.splits()).extracting(StateSplit::originalStateId).containsExactly("rojo");
        assertClear(preview, StateReach.LARGEST);
    }

    @Test
    void severalSplitsNeverOverlapEachOtherNorTheOriginals() {
        for (StateReach reach : List.of(StateReach.LARGEST, WIDE)) {
            KindChangePreview preview = MachineKindChange.toMoore(threeSplits(), reach);

            assertThat(preview.splits()).hasSize(3);
            assertClear(preview, reach);
        }
    }

    @Test
    void aCopyStaysNextToItsOriginal() {
        KindChangePreview preview = MachineKindChange.toMoore(semaforoWithASplit(), StateReach.LARGEST);

        MachineState rojo = preview.result().state("rojo").orElseThrow();
        MachineState copy = copies(preview).getFirst();
        double contact = 2 * StateReach.LARGEST.of(rojo) + MachineKindChange.STATE_GAP;
        assertThat(distance(rojo, copy)).isGreaterThanOrEqualTo(contact).isLessThan(2 * contact);
    }

    @Test
    void aCopyFacesTheArrowsThatEnterIt() {
        // B' is entered only from A, far to B's right: it goes on B's right, not below it
        OutputAssignment zOn = new OutputAssignment("Z", true);
        List<MachineState> states = List.of(
                new MachineState("a", "A", new DiagramPoint(500, 0), List.of()),
                new MachineState("b", "B", new DiagramPoint(0, 0), List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t1", "b", "b", "", List.of()),
                new MachineTransition("t2", "a", "b", "", List.of(zOn)));
        StateMachine mealy = new StateMachine(states, transitions, Optional.of("a"), List.of(), List.of("Z"), false,
                false, StateMachine.EDGE_FALLING, List.of());

        KindChangePreview preview = MachineKindChange.toMoore(mealy, StateReach.LARGEST);

        MachineState copy = copies(preview).getFirst();
        assertThat(copy.position().x()).isPositive();
        assertThat(Math.abs(copy.position().y())).isLessThan(copy.position().x());
    }

    /** Every new state keeps the gap from every other state and stays off every note. */
    private static void assertClear(KindChangePreview preview, StateReach reach) {
        List<MachineState> copies = copies(preview);
        assertThat(copies).isNotEmpty();
        for (MachineState copy : copies) {
            for (MachineState other : preview.result().states()) {
                if (!other.id().equals(copy.id())) {
                    assertThat(distance(copy, other)).as("%s and %s", copy.name(), other.name())
                            .isGreaterThanOrEqualTo(reach.of(copy) + reach.of(other) + MachineKindChange.STATE_GAP);
                }
            }
            for (MachineNote note : preview.result().notes()) {
                double nearestX = Math.clamp(copy.position().x(), note.position().x(),
                        note.position().x() + note.width());
                double nearestY = Math.clamp(copy.position().y(), note.position().y(),
                        note.position().y() + note.height());
                assertThat(Math.hypot(copy.position().x() - nearestX, copy.position().y() - nearestY))
                        .as("%s and the note", copy.name()).isGreaterThanOrEqualTo(reach.of(copy));
            }
        }
    }

    private static List<MachineState> copies(KindChangePreview preview) {
        Set<String> originalIds = new HashSet<>();
        preview.original().states().forEach(state -> originalIds.add(state.id()));
        List<MachineState> copies = new ArrayList<>();
        preview.result().states().stream().filter(state -> !originalIds.contains(state.id())).forEach(copies::add);
        return copies;
    }

    private static double distance(MachineState one, MachineState other) {
        return Math.hypot(one.position().x() - other.position().x(), one.position().y() - other.position().y());
    }
}
