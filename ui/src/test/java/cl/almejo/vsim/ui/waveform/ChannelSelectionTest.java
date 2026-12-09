package cl.almejo.vsim.ui.waveform;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChannelSelectionTest {

    private static final List<String> ROWS = List.of("p1", "p2", "p3", "p4", "p5");

    private final ChannelSelection selection = new ChannelSelection();

    @Test
    void aClickSelectsThatRowAlone() {
        selection.click("p2");
        selection.click("p4");

        assertThat(selection.ids(ROWS)).containsExactly("p4");
        assertThat(selection.primary()).contains("p4");
    }

    @Test
    void controlClickAddsAndTakesAwayARow() {
        selection.click("p1");
        selection.toggle("p3");
        selection.toggle("p5");
        selection.toggle("p1");

        assertThat(selection.ids(ROWS)).containsExactly("p3", "p5");
        assertThat(selection.size()).isEqualTo(2);
    }

    @Test
    void shiftClickSelectsTheRangeFromTheLastClickedRowInEitherDirection() {
        selection.click("p4");
        selection.apply(RowClick.RANGE, "p2", ROWS);
        assertThat(selection.ids(ROWS)).containsExactly("p2", "p3", "p4");

        selection.apply(RowClick.RANGE, "p5", ROWS);
        assertThat(selection.ids(ROWS)).containsExactly("p4", "p5");
    }

    @Test
    void controlShiftClickAddsTheRangeToWhatIsSelected() {
        selection.click("p1");
        selection.toggle("p3");
        selection.apply(RowClick.ADD_RANGE, "p5", ROWS);

        assertThat(selection.ids(ROWS)).containsExactly("p1", "p3", "p4", "p5");
    }

    @Test
    void shiftClickWithoutAnEarlierClickSelectsThatRowAlone() {
        selection.apply(RowClick.RANGE, "p3", ROWS);

        assertThat(selection.ids(ROWS)).containsExactly("p3");
        assertThat(selection.primary()).contains("p3");
    }

    @Test
    void selectAllAndClear() {
        selection.selectAll(ROWS);
        assertThat(selection.ids(ROWS)).containsExactlyElementsOf(ROWS);

        selection.clear();
        assertThat(selection.isEmpty()).isTrue();
        assertThat(selection.primary()).isEmpty();
    }

    @Test
    void channelsThatAreGoneLeaveTheSelection() {
        selection.click("p1");
        selection.toggle("p2");
        selection.toggle("p3");

        selection.retain(List.of("p2", "p9"));

        assertThat(selection.ids(List.of("p2", "p9"))).containsExactly("p2");
        assertThat(selection.contains("p3")).isFalse();
        assertThat(selection.primary()).contains("p2");
    }

    @Test
    void theIdsFollowTheRowOrderNotTheClickOrder() {
        selection.click("p5");
        selection.toggle("p1");

        assertThat(selection.ids(ROWS)).containsExactly("p1", "p5");
        assertThat(selection.primary()).contains("p1");
    }
}
