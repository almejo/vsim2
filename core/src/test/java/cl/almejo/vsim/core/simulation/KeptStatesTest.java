package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** The engine states kept between two photos while going from one time to another ({@link KeptStates}). */
class KeptStatesTest {

    private static final long LIMIT = 256L * 1024 * 1024;
    private static final int EVENTS_PER_PHOTO = 4_000;
    private static final long EVENTS_PER_STATE = 200;
    /** A time of this circuit has fewer events than this: a state waits for the end of its time. */
    private static final long EVENTS_PER_TIME = 60;
    private static final long PLENTY = 1L << 30;

    private final SimulationEngine engine =
            new ExampleSimulation(BundledCircuits.builders().get("counter-4-bits").get(), Map.of()).engine();
    private final EngineHistory history = ranWithHistory();

    private EngineHistory ranWithHistory() {
        engine.setEventsPerPhoto(EVENTS_PER_PHOTO);
        engine.setHistoryEnabled(true, LIMIT);
        while (engine.engineHistory().orElseThrow().photoCount() < 5) {
            engine.advance(100);
        }
        return engine.engineHistory().orElseThrow();
    }

    private long timeInSpan(int photo, double share) {
        long from = photoTime(photo);
        return from + (long) (share * (photoTime(photo + 1) - from));
    }

    private long photoTime(int index) {
        EngineHistory.Checkpoint photo = history.newestPhoto();
        for (int older = history.photoCount() - 2; older >= index; older--) {
            photo = history.olderPhoto(older, photo);
        }
        return photo.mark().position().time();
    }

    /** The state kept for {@code time}, the engine back where it was. */
    private EngineHistory.Checkpoint startFor(KeptStates kept, long time) {
        EngineHistory.Place place = history.here();
        EngineHistory.Checkpoint start = kept.startFor(time, place);
        history.putBack(place);
        return start;
    }

    /** The events to re-simulate from {@code start} to the last one by {@code time}. */
    private long eventsTo(long time, EngineHistory.Checkpoint start) {
        return engine.goToTime(time).orElseThrow().eventsRun() - start.mark().eventsRun();
    }

    @Test
    void onceASpanWasWalkedEveryTimeInItHasAStateCloseBefore() {
        KeptStates kept = new KeptStates(history, EVENTS_PER_STATE, PLENTY);
        startFor(kept, timeInSpan(1, 0.5));
        long bytes = kept.estimatedBytes();
        Random random = new Random(3);

        for (int jump = 0; jump < 40; jump++) {
            long time = timeInSpan(1, random.nextDouble());
            EngineHistory.Checkpoint start = startFor(kept, time);

            assertThat(start.mark().position().time()).isLessThanOrEqualTo(time);
            assertThat(eventsTo(time, start)).isBetween(0L, EVENTS_PER_STATE + EVENTS_PER_TIME);
            assertThat(startFor(kept, time)).as("the same one: nothing walked again").isSameAs(start);
        }
        assertThat(kept.estimatedBytes()).isEqualTo(bytes);
    }

    @Test
    void heavyStatesAreSpreadWiderSoTheSpanStaysUnderItsBytes() {
        long stateBytes = history.newestPhoto().estimatedBytes();
        long room = 4 * stateBytes + stateBytes / 2;
        KeptStates kept = new KeptStates(history, EVENTS_PER_STATE, room);
        long farthest = 0;

        for (int share = 0; share < 20; share++) {
            long time = timeInSpan(1, share / 20.0);
            farthest = Math.max(farthest, eventsTo(time, startFor(kept, time)));
            assertThat(kept.estimatedBytes()).isBetween(2 * stateBytes, room);
        }
        assertThat(farthest).as("spread evenly over the span, not bunched at its start")
                .isBetween(EVENTS_PER_STATE + EVENTS_PER_TIME, EVENTS_PER_PHOTO / 2L);
    }

    @Test
    void aStateHeavierThanASpanMayHoldIsNotKept() {
        KeptStates kept = new KeptStates(history, EVENTS_PER_STATE, 1);

        EngineHistory.Checkpoint start = startFor(kept, timeInSpan(1, 0.5));

        assertThat(start.mark().position().time()).isEqualTo(photoTime(1));
        assertThat(kept.estimatedBytes()).isZero();
    }

    @Test
    void onlyTheTwoLastSpansAreHeld() {
        KeptStates kept = new KeptStates(history, EVENTS_PER_STATE, PLENTY);
        startFor(kept, timeInSpan(0, 0.5));
        EngineHistory.Checkpoint second = startFor(kept, timeInSpan(1, 0.5));
        EngineHistory.Checkpoint third = startFor(kept, timeInSpan(2, 0.5));
        long two = kept.estimatedBytes();
        EngineHistory.Checkpoint fourth = startFor(kept, timeInSpan(3, 0.5));

        assertThat(kept.estimatedBytes()).isBetween(two / 2, two * 3 / 2);
        assertThat(startFor(kept, timeInSpan(2, 0.5))).isSameAs(third);
        assertThat(startFor(kept, timeInSpan(3, 0.5))).isSameAs(fourth);
        assertThat(startFor(kept, timeInSpan(1, 0.5))).isNotSameAs(second);
        kept.clear();
        assertThat(kept.estimatedBytes()).isZero();
    }

    @Test
    void theLastSpanGrowsWithTheRun() {
        KeptStates kept = new KeptStates(history, EVENTS_PER_STATE, PLENTY);
        startFor(kept, engine.now());
        engine.setEventsPerPhoto(1_000_000);
        engine.advance(20_000);
        HistorySummary summary = engine.historySummary();
        long time = summary.head().orElseThrow().time() - 1;

        EngineHistory.Checkpoint start = startFor(kept, time);

        assertThat(eventsTo(time, start)).isLessThanOrEqualTo(EVENTS_PER_STATE + EVENTS_PER_TIME);
    }
}
