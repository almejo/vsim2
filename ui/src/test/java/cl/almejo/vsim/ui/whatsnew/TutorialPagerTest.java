package cl.almejo.vsim.ui.whatsnew;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The pages of «Primeros pasos» as numbers, without a panel: where it is, where it may go, what «Siguiente» does. */
class TutorialPagerTest {

    private final TutorialPager pager = new TutorialPager(5);

    @Test
    void startsOnTheFirstPageWhereThereIsNoGoingBack() {
        assertThat(pager.page()).isEqualTo(1);
        assertThat(pager.canGoBack()).isFalse();
        assertThat(pager.primaryCloses()).isFalse();
        assertThat(pager.previous()).isFalse();
        assertThat(pager.page()).isEqualTo(1);
    }

    @Test
    void nextAndPreviousMoveOnePageAndStopAtTheEnds() {
        assertThat(pager.next()).isTrue();
        assertThat(pager.next()).isTrue();
        assertThat(pager.page()).isEqualTo(3);
        assertThat(pager.canGoBack()).isTrue();
        assertThat(pager.previous()).isTrue();
        assertThat(pager.page()).isEqualTo(2);

        pager.show(5);
        assertThat(pager.primaryCloses()).isTrue();
        assertThat(pager.next()).isFalse();
        assertThat(pager.page()).isEqualTo(5);
    }

    @Test
    void aPageOutOfTheRangeChangesNothing() {
        pager.show(3);

        assertThat(pager.show(0)).isFalse();
        assertThat(pager.show(6)).isFalse();
        assertThat(pager.page()).isEqualTo(3);
        assertThat(pager.show(4)).isTrue();
        assertThat(pager.page()).isEqualTo(4);
    }

    @Test
    void thePrimaryButtonGoesOnAndClosesOnTheLastPage() {
        assertThat(pager.primaryCloses()).isFalse();
        pager.show(5);
        assertThat(pager.primaryCloses()).isTrue();
    }
}
