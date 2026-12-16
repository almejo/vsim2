package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The drag of the line of now, without a window: one pixel per unit, the history from 100 to 300 and now at 300. */
class NowDragTest {

    private static final int WIDTH = 400;

    private final TimeAxis axis = new TimeAxis();
    private final FakeStage stage = new FakeStage();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private final NowDrag drag = new NowDrag(stage, axis, ticker, ticker::now);

    /** A simulation that notes what it is told; the line is wherever the drag puts it. */
    private static final class FakeStage implements NowDrag.Stage {
        private Optional<String> reason = Optional.empty();
        private long now = 300;
        private long oldest = 100;
        private long newest = 300;
        private NowDrag.Interruption interruption = NowDrag.Interruption.NONE;
        private final List<Long> asked = new ArrayList<>();
        private final List<String> told = new ArrayList<>();

        @Override public Optional<String> reasonAgainst() { return reason; }
        @Override public long now() { return now; }
        @Override public long oldest() { return oldest; }
        @Override public long newest() { return newest; }
        @Override public NowDrag.Interruption interruption() { return interruption; }
        @Override public void started() { told.add("started"); }
        @Override public void refused(String why) { told.add("refused " + why); }
        @Override public void limitReached(NowDrag.Limit limit) { told.add(limit.name()); }
        @Override public void viewMoved() { }
        @Override public void ended(NowDrag.Interruption why) { told.add("ended " + why); }

        @Override
        public void goTo(long time) {
            now = time;
            asked.add(time);
        }
    }

    @BeforeEach
    void oneUnitPerPixel() {
        axis.setWidth(WIDTH);
        axis.fit(0, WIDTH);
    }

    @Test
    void threePixelsAreAClickAndFourADrag() {
        drag.press(300);
        drag.move(297);
        assertThat(drag.isDragging()).isFalse();
        assertThat(drag.release()).as("a click").isTrue();
        assertThat(stage.told).isEmpty();
        assertThat(stage.asked).isEmpty();

        drag.press(300);
        drag.move(296);
        assertThat(drag.isDragging()).isTrue();
        assertThat(stage.asked).containsExactly(296L);
        assertThat(drag.release()).as("not a click").isFalse();
        assertThat(stage.told).containsExactly("started", "ended NONE");
        assertThat(ticker.isRunning()).isFalse();
    }

    @Test
    void theLineGoesWhereTheMouseIsBothWaysAndTheSamePlaceIsAskedOnce() {
        drag.press(300);
        drag.move(200);
        drag.move(200);
        drag.move(150);
        drag.move(240);

        assertThat(stage.asked).containsExactly(200L, 150L, 240L);
    }

    @Test
    void theFirstMoveAlwaysAsksSoARunPausesEvenWhereItIs() {
        drag.press(300);
        drag.move(310); // past the newest: it stays at 300

        assertThat(stage.asked).containsExactly(300L);
    }

    @Test
    void pastEachLimitItStopsThereAndSaysItOncePerArrival() {
        drag.press(300);
        drag.move(60);
        drag.move(50);
        assertThat(stage.now).isEqualTo(100);
        assertThat(stage.told).containsExactly("started", "OLDEST");

        drag.move(150);
        drag.move(90);
        assertThat(stage.told).containsExactly("started", "OLDEST", "OLDEST");
        drag.move(320);
        drag.move(330);
        assertThat(stage.now).isEqualTo(300);
        assertThat(stage.told).containsExactly("started", "OLDEST", "OLDEST", "NEWEST");
    }

    @Test
    void withTheHistoryOffItOnlySaysWhyOnce() {
        stage.reason = Optional.of("off");
        drag.press(300);
        drag.move(250);
        drag.move(200);

        assertThat(stage.told).containsExactly("refused off");
        assertThat(stage.asked).isEmpty();
        assertThat(ticker.isRunning()).isFalse();
        assertThat(drag.release()).as("nor is it a click").isFalse();
    }

    @Test
    void nearASideTheViewMovesByItselfWithTheMouseStillUntilALittlePastTheLimit() {
        axis.fit(150, 150 + WIDTH); // the oldest instant is 50 px out of sight at the left
        stage.now = 300;
        drag.press(150);
        drag.move(10); // 14 px inside the margin
        double start = axis.startTime();

        ticker.advance(100);

        assertThat(axis.startTime()).isLessThan(start);
        assertThat(stage.now).as("now goes with the view").isEqualTo(Math.round(axis.timeAt(10)));
        ticker.advance(10_000);
        assertThat(stage.now).isEqualTo(100);
        assertThat(stage.told).containsExactly("started", "OLDEST");
        double end = axis.startTime();
        assertThat(end).isCloseTo(70, within(11.0));
        ticker.advance(1_000);
        assertThat(axis.startTime()).as("it stops at the limit").isEqualTo(end);
    }

    @Test
    void theFurtherOutTheFasterTheViewMovesAndTheReleaseStopsIt() {
        stage.oldest = 0;
        stage.now = 100_000;
        stage.newest = 100_000;
        axis.fit(99_700, 99_700 + WIDTH);
        drag.press(300);
        drag.move(20);
        double before = axis.startTime();
        ticker.advance(160);
        double slow = before - axis.startTime();

        drag.move(-200);
        before = axis.startTime();
        ticker.advance(160);
        double fast = before - axis.startTime();

        assertThat(slow).isPositive();
        assertThat(fast).isGreaterThan(slow * 5);
        drag.release();
        before = axis.startTime();
        ticker.advance(160);
        assertThat(axis.startTime()).isEqualTo(before);
    }

    @Test
    void theSideScrollLeavesSeguirOn() {
        axis.setFollowing(true);
        stage.oldest = 0;
        axis.hold();
        axis.setFollowing(true);
        drag.press(300);
        drag.move(5);
        ticker.advance(50);

        assertThat(axis.isFollowing()).isTrue();
    }

    @Test
    void escapeTakesItBackToWhereItStartedAndTheRestOfTheGestureDoesNothing() {
        drag.press(300);
        drag.move(150);
        drag.cancel();

        assertThat(stage.asked).containsExactly(150L, 300L);
        assertThat(drag.isDragging()).isFalse();
        assertThat(ticker.isRunning()).isFalse();
        drag.move(120);
        assertThat(stage.asked).containsExactly(150L, 300L);
        assertThat(drag.release()).as("not a click").isFalse();
    }

    @Test
    void losingTheMouseEndsItWhereItIs() {
        drag.press(300);
        drag.move(150);
        drag.stop();
        drag.move(120);

        assertThat(stage.asked).containsExactly(150L);
        assertThat(stage.told).containsExactly("started", "ended NONE");
        assertThat(ticker.isRunning()).isFalse();
        assertThat(drag.release()).isFalse();
    }

    @Test
    void whatMovesTheSimulationOrEndsItsHistoryEndsTheDragWithTheMouseStill() {
        for (NowDrag.Interruption why : List.of(NowDrag.Interruption.MOVED, NowDrag.Interruption.HISTORY_GONE)) {
            stage.told.clear();
            stage.interruption = NowDrag.Interruption.NONE;
            drag.press(300);
            drag.move(200);
            stage.interruption = why;

            ticker.advance(32);

            assertThat(stage.told).containsExactly("started", "ended " + why);
            assertThat(ticker.isRunning()).isFalse();
            drag.move(150);
            assertThat(stage.now).isEqualTo(200);
            assertThat(drag.release()).isFalse();
        }
    }

    @Test
    void aHistoryThatLosesItsOldestPartOrItsFutureLimitsItAgainWithTheMouseStill() {
        drag.press(300);
        drag.move(150);
        stage.oldest = 180;
        ticker.advance(32);
        assertThat(stage.now).isEqualTo(180);

        drag.move(250);
        stage.newest = 220;
        ticker.advance(32);
        assertThat(stage.now).isEqualTo(220);
    }

    @Test
    void pressedInsideTheMarginTheViewWaitsUntilTheMouseLeavesItOnce() {
        stage.newest = 1_000;
        stage.now = 390;
        drag.press(390);
        drag.move(383);
        ticker.advance(300);
        assertThat(axis.startTime()).as("a slow start towards the past").isZero();
        assertThat(stage.now).isEqualTo(383);

        drag.move(300);
        drag.move(383);
        ticker.advance(300);
        assertThat(axis.startTime()).as("it left the margin and came back").isPositive();
    }

    @Test
    void pressedInsideTheMarginGoingFurtherToThatSideMovesTheViewAtOnce() {
        stage.newest = 1_000;
        stage.now = 380;
        drag.press(380);
        drag.move(390);
        ticker.advance(300);
        assertThat(axis.startTime()).isPositive();
    }

    @Test
    void pressedInsideOneMarginTheOtherOneMovesTheViewAtOnce() {
        stage.oldest = -1_000;
        stage.now = 390;
        drag.press(390);
        drag.move(5);
        ticker.advance(300);
        assertThat(axis.startTime()).isNegative();
    }
}
