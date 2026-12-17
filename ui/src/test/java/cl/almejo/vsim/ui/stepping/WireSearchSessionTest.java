package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What happens between asking for a search and its end: the strip after 0.3 s, the notices, every way it ends. */
class WireSearchSessionTest {

    private static final NetChangeRequest FULL = new NetChangeRequest("net-1", "Lleno", false);

    private final FakeSearchEngine engine = new FakeSearchEngine();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private final List<String> events = new ArrayList<>();
    private final List<String> notices = new ArrayList<>();
    private final WireSearchSession session = new WireSearchSession(engine, new RecordingStrip(), text -> {
        events.add("notice");
        notices.add(text);
    }, ticker, ticker::now);

    private final class RecordingStrip implements WireSearchSession.Strip {
        @Override
        public void show(String text, Runnable onStop) {
            events.add("strip: " + text);
        }

        @Override
        public void hide() {
            events.add("hide");
        }
    }

    @Test
    void theStripComesOnlyAfterAThirdOfASecondAndKeepsTheTimeMoving() {
        session.start(FULL);
        engine.goesOn(FULL, 10);

        ticker.advance(250);
        assertThat(events).doesNotContain("strip: Buscando el próximo cambio de «Lleno»… t = 10");

        engine.goesOn(FULL, 12_345);
        ticker.advance(100);

        assertThat(events).contains("strip: Buscando el próximo cambio de «Lleno»… t = 12.345");
        assertThat(engine.asked()).containsExactly(FULL);
        assertThat(session.going()).isTrue();
    }

    @Test
    void aSearchThatFindsQuicklyNeverFlashesTheStripNorSaysAnything() {
        session.start(FULL);
        engine.ends(FULL, Outcome.FOUND, 7);

        ticker.advance(100);

        assertThat(events).containsExactly("hide");
        assertThat(session.going()).isFalse();
    }

    @Test
    void theStripGoesBeforeTheFinalNoticeIsShown() {
        session.start(FULL);
        engine.goesOn(FULL, 5);
        ticker.advance(400);
        engine.ends(FULL, Outcome.LIMIT, 1_000_000);
        events.clear();

        ticker.advance(100);

        assertThat(events).containsExactly("hide", "notice");
        assertThat(notices).singleElement().asString().contains("un millón de instantes");
    }

    @Test
    void theNoticesOfTheOutcomesThatSayOne() {
        for (Outcome outcome : List.of(Outcome.STABLE, Outcome.NOTHING_EARLIER)) {
            notices.clear();
            session.start(FULL);
            engine.ends(FULL, outcome, 3);
            ticker.advance(100);
            assertThat(notices).hasSize(1);
        }
        for (Outcome silent : List.of(Outcome.FOUND, Outcome.PAUSED)) {
            notices.clear();
            session.start(FULL);
            engine.ends(FULL, silent, 3);
            ticker.advance(100);
            assertThat(notices).as(silent.name()).isEmpty();
        }
    }

    @Test
    void stoppingItYourselfSaysSoOnceAndAskedTheEngineToStop() {
        session.start(FULL);
        engine.goesOn(FULL, 99);
        ticker.advance(400);

        session.stopByUser();
        engine.ends(FULL, Outcome.STOPPED, 99);
        ticker.advance(100);
        ticker.advance(100);

        assertThat(engine.stops()).isEqualTo(1);
        assertThat(notices).singleElement().asString().startsWith("Detuviste la búsqueda en t = 99");
    }

    @Test
    void pausingWithTheButtonOfTheToolbarCountsAsStoppingItYourself() {
        session.start(FULL);
        engine.goesOn(FULL, 5);

        engine.pauseOnce();
        engine.ends(FULL, Outcome.STOPPED, 5);
        ticker.advance(100);

        assertThat(notices).hasSize(1);
    }

    @Test
    void anEditOrAnotherOrderThatEndsItSaysNothing() {
        session.start(FULL);
        engine.goesOn(FULL, 5);
        ticker.advance(400);

        engine.ends(FULL, Outcome.STOPPED, 5);
        ticker.advance(100);

        assertThat(notices).isEmpty();
        assertThat(events).endsWith("hide");
        assertThat(session.going()).isFalse();
    }

    @Test
    void aSearchEndedWithNoReportAFailureOrRestartTakesTheStripAwayInSilence() {
        session.start(FULL);
        engine.goesOn(FULL, 5);
        ticker.advance(400);

        engine.givesUp();
        ticker.advance(100);

        assertThat(notices).isEmpty();
        assertThat(events).endsWith("hide");
        assertThat(session.going()).isFalse();
        assertThat(ticker.isRunning()).isFalse();
    }

    @Test
    void aRequestTheEngineIgnoredIsForgottenAfterAWhileAndThenNoLongerClaimsEsc() {
        session.start(FULL);

        assertThat(session.going()).as("still queued, for all it is known").isTrue();
        ticker.advance(3_000);

        assertThat(session.going()).isFalse();
        assertThat(ticker.isRunning()).isFalse();
        assertThat(notices).isEmpty();
    }

    @Test
    void aSearchOfTheAiOrAnOlderReportNeverGivesNoticesNorAStrip() {
        engine.ends(FULL, Outcome.STABLE, 1); // an older one
        NetChangeRequest other = new NetChangeRequest("net-9", "Otro", false);
        session.start(FULL);
        engine.goesOn(other, 4);

        ticker.advance(1_000);

        assertThat(events).doesNotContain("strip: Buscando el próximo cambio de «Otro»… t = 4");
        assertThat(notices).isEmpty();
    }

    @Test
    void anEqualSearchOfAnotherViewGivesThisOneNeitherAStripNorANotice() {
        NetChangeRequest anothers = new NetChangeRequest(FULL.netId(), FULL.label(), FULL.backward());
        session.start(FULL); // ignored by the engine: the other view's goes on
        engine.goesOn(anothers, 4);
        ticker.advance(1_000);
        engine.ends(anothers, Outcome.STABLE, 9);
        ticker.advance(100);

        assertThat(events).isEmpty();
    }

    @Test
    void disposingMidSearchStopsItTakesTheStripAndTheTickerAway() {
        session.start(FULL);
        engine.goesOn(FULL, 5);
        ticker.advance(400);

        session.dispose();

        assertThat(engine.stops()).isEqualTo(1);
        assertThat(events).endsWith("hide");
        assertThat(ticker.isRunning()).isFalse();
        session.dispose();
        assertThat(engine.stops()).isEqualTo(1);
    }

    @Test
    void aSecondRequestWhileOneGoesOnIsLeftToTheEngineWhichIgnoresIt() {
        session.start(FULL);
        engine.goesOn(FULL, 5);
        NetChangeRequest back = new NetChangeRequest("net-1", "Lleno", true);

        session.start(back);

        assertThat(engine.asked()).containsExactly(FULL);
    }

    @Test
    void aRequestStillQueuedIsGoingSoANewOneIsIgnoredUntilItEndsOrExpires() {
        session.start(FULL);

        assertThat(session.going()).as("the engine has not begun it yet").isTrue();
        session.start(FULL);
        assertThat(engine.asked()).hasSize(1);

        ticker.advance(2_500); // the engine ignored it: forgotten
        assertThat(session.going()).isFalse();
        session.start(FULL);
        assertThat(engine.asked()).hasSize(2);
    }

    @Test
    void askingAgainForAForgottenSearchThatTheEngineBeginsLateIsTheSameSearch() {
        session.start(FULL);
        ticker.advance(2_500); // the engine is busy: forgotten
        session.start(new NetChangeRequest(FULL.netId(), FULL.label(), FULL.backward()));
        engine.goesOn(FULL, 5); // the first one begins and the second is ignored
        ticker.advance(400);

        assertThat(events).contains("strip: Buscando el próximo cambio de «Lleno»… t = 5");
        session.dispose();
        assertThat(engine.stopped()).singleElement().isSameAs(FULL);
    }

    @Test
    void disposeStopsARequestTheEngineHasNotBegunYet() {
        session.start(FULL);

        session.dispose();

        assertThat(engine.stops()).isEqualTo(1);
    }
}
