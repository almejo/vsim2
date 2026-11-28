package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.minimap.MapItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class MachineBoxesTest {

    private static final MachineNote NOTE = new MachineNote("n1", new DiagramPoint(80, 160), 160, 120,
            StickyColor.YELLOW, "Hola");
    private static final MachineText TEXT = new MachineText("t1", new DiagramPoint(400, 40), "Un texto libre");

    private Optional<StateMachine> shown = Optional.empty();
    private final MachineBoxes boxes = new MachineBoxes(() -> shown);

    private static StateMachine withoutStates() {
        return new StateMachine(List.of(), List.of(), Optional.empty(), List.of(), List.of(), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    @Test
    void aMachineWithOnlyANoteHasTheNoteAsItsExtent() {
        shown = Optional.of(withoutStates().withNotes(List.of(NOTE)));

        assertThat(boxes.items()).hasSize(1);
        assertThat(boxes.extent()).contains(boxes.items().getFirst().bounds());
    }

    @Test
    void aMachineWithOnlyATextHasTheTextAsItsExtent() {
        shown = Optional.of(withoutStates().withTexts(List.of(TEXT)));

        assertThat(boxes.items()).extracting(MapItem::kind).containsExactly(MapItem.Kind.NOTE);
        assertThat(boxes.extent()).contains(boxes.items().getFirst().bounds());
    }

    @Test
    void theExtentHoldsTheStatesAndTheNotesAround() {
        shown = Optional.of(StateMachine.initial().withNotes(List.of(NOTE)));

        Bounds extent = boxes.extent().orElseThrow();

        assertThat(boxes.items()).hasSize(2);
        boxes.items().forEach(item -> assertThat(extent.contains(item.bounds())).isTrue());
    }

    @Test
    void noMachineIsNothingToShow() {
        assertThat(boxes.items()).isEmpty();
        assertThat(boxes.lines()).isEmpty();
        assertThat(boxes.extent()).isEmpty();
    }

    @Test
    void anEqualCopyOfTheMachineIsNotRebuiltButAnEditIs() {
        shown = Optional.of(StateMachine.initial());
        long first = boxes.revision();

        shown = Optional.of(StateMachine.initial());
        assertThat(boxes.revision()).isEqualTo(first);

        shown = Optional.of(StateMachine.initial().withNotes(List.of(NOTE)));
        assertThat(boxes.revision()).isGreaterThan(first);
    }

    @Test
    void theMachineGoingAwayIsOneMoreRevision() {
        shown = Optional.of(StateMachine.initial());
        long first = boxes.revision();

        shown = Optional.empty();

        assertThat(boxes.revision()).isGreaterThan(first);
        assertThat(boxes.items()).isEmpty();
    }
}
