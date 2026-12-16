package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

/**
 * Measures «Play hacia atrás» as the simulation thread plays it, with the default photo interval (tagged, not in the
 * normal suite; run it alone: {@code ./gradlew :core:measureHistory --tests '*PlaybackMeasurementTest'}): how long the
 * thread is blocked at a time (its ticks), how long from ◀ to the first instant that moves, the longest wait between
 * two instants shown, how long «Pausar» takes and the bytes of frames and states held. Prints a markdown table.
 */
@Tag("measurement")
class PlaybackMeasurementTest {

    private static final long LIMIT = 512L * 1024 * 1024;
    private static final long CHUNK = 20_000;
    private static final long EVENTS = 1_000_000;
    private static final double[] SPEEDS = {1, 100, Double.POSITIVE_INFINITY};
    private static final long LONGEST_PLAYBACK_NANOS = TimeUnit.SECONDS.toNanos(10);
    /** What the thread's loop waits between two ticks that left nothing to do. */
    private static final long PARK_NANOS = TimeUnit.MILLISECONDS.toNanos(2);

    private record Subject(String name, Supplier<SimulationEngine> engineSupplier) {
    }

    private static SimulationEngine bundled(String id) {
        return new ExampleSimulation(BundledCircuits.builders().get(id).get(), Map.of()).engine();
    }

    private static String millis(long nanos) {
        return String.format("%.1f", nanos / 1e6);
    }

    @Test
    void measure() {
        List<Subject> subjects = List.of(
                new Subject("counter-4-bits", () -> bundled("counter-4-bits")),
                new Subject("big (1500 stages)", () -> HistoryMeasurementTest.bigCircuit(1_500)));
        System.out.println("## Play hacia atrás, a photo every " + HistoryLimits.DEFAULT_EVENTS_PER_PHOTO
                + " events\n");
        System.out.println(
                "| circuit | speed | ◀ to first frame ms | longest block ms | p99 block ms | blocks > 30 ms |"
                + " longest wait between frames ms | frames/s | «Pausar» ms | most held KB | played t |");
        System.out.println("|---|---|---|---|---|---|---|---|---|---|---|");
        for (Subject subject : subjects) {
            if (subject.name().contains(System.getProperty("vsim.measure.only", ""))) {
                measure(subject, Double.POSITIVE_INFINITY, false); // warm-up
                for (double speed : SPEEDS) {
                    measure(subject, speed, true);
                }
            }
        }
    }

    private static void measure(Subject subject, double speed, boolean print) {
        SimulationEngine engine = subject.engineSupplier().get();
        engine.setHistoryEnabled(true, LIMIT);
        while (engine.eventsRun() < EVENTS) {
            engine.advance(CHUNK);
        }
        SimulationThread thread = new SimulationThread(engine);
        thread.setSpeed(speed);
        thread.pause();
        thread.tick();
        long startTime = thread.latestSnapshot().time();
        List<Long> blocks = new ArrayList<>();
        long begin = System.nanoTime();
        thread.playBackward();
        long firstFrame = -1;
        long lastFrame = begin;
        long longestWait = 0;
        long frames = 0;
        long mostBytes = 0;
        SimulationSnapshot shown = thread.latestSnapshot();
        do {
            long before = System.nanoTime();
            thread.tick();
            long after = System.nanoTime();
            blocks.add(after - before);
            mostBytes = Math.max(mostBytes, thread.playbackBytes());
            if (thread.latestSnapshot().time() != shown.time()) {
                shown = thread.latestSnapshot();
                if (firstFrame < 0) {
                    firstFrame = after - begin;
                } else {
                    longestWait = Math.max(longestWait, after - lastFrame);
                }
                lastFrame = after;
                frames++;
            }
            if (!thread.saturated()) {
                LockSupport.parkNanos(PARK_NANOS);
            }
        } while (thread.playingBackward() && System.nanoTime() - begin < LONGEST_PLAYBACK_NANOS);
        double seconds = (System.nanoTime() - begin) / 1e9;
        long beforePause = System.nanoTime();
        thread.pause();
        thread.tick();
        long pause = System.nanoTime() - beforePause;
        if (print) {
            Collections.sort(blocks);
            System.out.println("| " + subject.name() + " | " + (Double.isInfinite(speed) ? "max" : "x" + speed)
                    + " | " + millis(firstFrame) + " | " + millis(blocks.getLast())
                    + " | " + millis(blocks.get(blocks.size() * 99 / 100))
                    + " | " + blocks.stream().filter(block -> block > 30_000_000L).count()
                    + " | " + millis(longestWait) + " | " + String.format("%.0f", frames / seconds)
                    + " | " + millis(pause) + " | " + mostBytes / 1024
                    + " | " + (startTime - shown.time()) + " |");
        }
    }
}
