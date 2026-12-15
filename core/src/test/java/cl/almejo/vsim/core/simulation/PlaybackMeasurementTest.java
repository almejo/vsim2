package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Measures «Play hacia atrás» (tagged, not in the normal suite; run it alone, `./gradlew :core:measureHistory
 * -PmeasureOnly=…` style with {@code --tests '*PlaybackMeasurementTest'}): the time to build one segment of frames, the
 * frames per segment and their bytes, the cost of moving back one instant and of building a published snapshot, and
 * so how many instants per second a playback can show. Prints a markdown table.
 */
@Tag("measurement")
class PlaybackMeasurementTest {

    private static final long LIMIT = 512L * 1024 * 1024;
    private static final int[] EVENTS_PER_PHOTO = {1_000, 10_000};
    private static final long CHUNK = 20_000;
    private static final int MAXIMUM_SEGMENTS = 12;

    private record Subject(String name, Supplier<SimulationEngine> engineSupplier, long events) {
    }

    private static SimulationEngine bundled(String id) {
        return new ExampleSimulation(BundledCircuits.builders().get(id).get(), Map.of()).engine();
    }

    private static void run(SimulationEngine engine, long events) {
        long chunks = 0;
        while (engine.eventsRun() < events && chunks < 400_000) {
            engine.advance(CHUNK);
            chunks++;
        }
    }

    private static long median(List<Long> values) {
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return sorted.isEmpty() ? 0 : sorted.get(sorted.size() / 2);
    }

    private static String millis(long nanos) {
        return String.format("%.3f", nanos / 1e6);
    }

    @Test
    void measure() {
        List<Subject> subjects = List.of(
                new Subject("counter-4-bits", () -> bundled("counter-4-bits"), 400_000),
                new Subject("big (1500 stages)", () -> HistoryMeasurementTest.bigCircuit(1_500), 400_000));
        System.out.println("## Play hacia atrás\n");
        System.out.println("| circuit | events/photo | segment build ms (med/max) | frames/segment (med) |"
                + " KB/segment (med) | step back µs/frame (without builds) | snapshot ms/published frame |"
                + " frames/s (every frame published, builds included) | frames/s (frames only, builds included) |");
        System.out.println("|---|---|---|---|---|---|---|---|---|");
        for (Subject subject : subjects) {
            if (subject.name().contains(System.getProperty("vsim.measure.only", ""))) {
                for (int eventsPerPhoto : EVENTS_PER_PHOTO) {
                    measure(subject, eventsPerPhoto, false); // warm-up
                    measure(subject, eventsPerPhoto, true);
                }
            }
        }
    }

    private void measure(Subject subject, int eventsPerPhoto, boolean print) {
        SimulationEngine engine = subject.engineSupplier().get();
        engine.setEventsPerPhoto(eventsPerPhoto);
        engine.setHistoryEnabled(true, LIMIT);
        run(engine, subject.events());
        EngineHistory history = engine.engineHistory().orElseThrow();
        List<Long> buildTimes = new ArrayList<>();
        List<Long> frameCounts = new ArrayList<>();
        List<Long> segmentBytes = new ArrayList<>();
        ReversePlayback playback = ReversePlayback.start(history, engine.snapshot(),
                segment -> timedSegment(engine, history, segment, buildTimes, frameCounts, segmentBytes))
                .orElseThrow();
        long frames = 0;
        long stepNanos = 0;
        long snapshotNanos = 0;
        while (buildTimes.size() <= MAXIMUM_SEGMENTS) {
            long before = System.nanoTime();
            boolean moved = playback.stepBack();
            long between = System.nanoTime();
            if (!moved) {
                break;
            }
            playback.snapshot();
            snapshotNanos += System.nanoTime() - between;
            stepNanos += between - before;
            frames++;
        }
        if (!print || frames == 0) {
            return;
        }
        // the segments after the first are built inside stepBack (none ahead here): its time holds them
        long builds = buildTimes.stream().skip(1).mapToLong(Long::longValue).sum();
        double perFrameAll = (stepNanos + snapshotNanos) / (double) frames;
        double perFrameOnly = stepNanos / (double) frames;
        System.out.println("| " + subject.name() + " | " + eventsPerPhoto
                + " | " + millis(median(buildTimes)) + " / " + millis(Collections.max(buildTimes))
                + " | " + median(frameCounts)
                + " | " + median(segmentBytes) / 1024
                + " | " + String.format("%.1f", (stepNanos - builds) / 1e3 / frames)
                + " | " + millis(snapshotNanos / frames)
                + " | " + String.format("%.0f", 1e9 / perFrameAll)
                + " | " + String.format("%.0f", 1e9 / perFrameOnly) + " |");
    }

    private static PlaybackSegment timedSegment(SimulationEngine engine, EngineHistory history,
                                                EngineHistory.Segment segment, List<Long> buildTimes,
                                                List<Long> frameCounts, List<Long> segmentBytes) {
        long start = System.nanoTime();
        PlaybackSegment.Builder frames = new PlaybackSegment.Builder(segment);
        history.walkSegment(segment, mark -> frames.add(mark, engine.snapshot(), Map.of()));
        PlaybackSegment built = frames.build();
        buildTimes.add(System.nanoTime() - start);
        frameCounts.add((long) built.size());
        segmentBytes.add(built.estimatedBytes());
        return built;
    }
}
