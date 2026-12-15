package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.simulation.history.SimulationHistory;
import cl.almejo.vsim.core.simulation.history.StepMark;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;

/**
 * The cost of the history of «volver atrás» (spec 2026-12-14-volver-atras-design §2, §8 risk 4): bytes per step, time
 * per photo, time per rewind and the slowdown of the forward run, for several values of
 * {@link EngineHistory#EVENTS_PER_PHOTO}. It is a measurement, not a check: tagged {@code measurement}, so the normal
 * {@code test} task skips it. Run it alone, on a quiet machine, with {@code ./gradlew :core:measureHistory}; it prints
 * markdown tables.
 */
@Tag("measurement")
class HistoryMeasurementTest {

    private static final int[] EVENTS_PER_PHOTO = {1_000, 10_000, 100_000};
    private static final long LIMIT = 512L * 1024 * 1024;
    private static final long SIXTY_FOUR_MEGABYTES = 64L * 1024 * 1024;
    private static final long CHUNK = 20_000;
    private static final int REPETITIONS = 5;
    private static final int REWIND_SAMPLES = 15;
    private static final int BIG_STAGES = 1_500;

    /** A circuit to measure: how to build its engine, how many events to run and what the user types meanwhile. */
    private record Subject(String name, Supplier<SimulationEngine> engineSupplier, long events, String typeInto) {
    }

    private static SimulationEngine bundled(String id) {
        return new ExampleSimulation(BundledCircuits.builders().get(id).get(), Map.of()).engine();
    }

    private static String keyboardId() {
        for (Component component : BundledCircuits.builders().get("hola-terminal").get().document().components()) {
            if (StandardComponentTypes.KEYBOARD.equals(component.typeId())) {
                return component.id().value();
            }
        }
        throw new IllegalStateException("no keyboard in hola-terminal");
    }

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        return new FlatComponent(id, registry.require(typeId), parameters);
    }

    private static FlatPinRef pin(String id, int index) {
        return new FlatPinRef(id, index);
    }

    /**
     * A big circuit: a ring of {@code stages} flip-flops whose D is the XOR of two earlier Qs (a pseudo-random ring that
     * never settles), an AND gate per stage hanging on two Qs, and a 256 x 8 RAM written on every clock cycle by an
     * address counter and a pass counter. About 3 x {@code stages} gates and flip-flops.
     */
    static SimulationEngine bigCircuit(int stages) {
        List<FlatComponent> components = new ArrayList<>();
        List<FlatNet> nets = new ArrayList<>();
        components.add(part("clock", StandardComponentTypes.CLOCK, Map.of("time-up", 50, "time-down", 50)));
        components.add(part("one", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "1")));
        List<FlatPinRef> clockPins = new ArrayList<>(List.of(pin("clock", 0)));
        for (int stage = 0; stage < stages; stage++) {
            components.add(part("f" + stage, StandardComponentTypes.FLIP_FLOP_DATA, Map.of()));
            components.add(part("x" + stage, StandardComponentTypes.XOR, Map.of()));
            components.add(part("a" + stage, StandardComponentTypes.AND, Map.of()));
            clockPins.add(pin("f" + stage, 2));
        }
        components.add(part("seed", StandardComponentTypes.XOR, Map.of()));
        for (int stage = 0; stage < stages; stage++) {
            List<FlatPinRef> qPins = new ArrayList<>(List.of(pin("f" + stage, 1)));
            qPins.add(pin("x" + (stage + 1) % stages, 0));
            qPins.add(pin("x" + (stage + 3) % stages, 1));
            qPins.add(pin("a" + stage, 0));
            qPins.add(pin("a" + (stage + 1) % stages, 1));
            nets.add(new FlatNet("q" + stage, qPins, 1, false));
            nets.add(new FlatNet("and" + stage, List.of(pin("a" + stage, 2)), 1, false));
            List<FlatPinRef> dPins = new ArrayList<>(List.of(pin("f" + stage, 0)));
            if (stage == 0) {
                dPins.add(pin("seed", 0));
                nets.add(new FlatNet("x0", List.of(pin("x0", 2), pin("seed", 0)), 1, false));
                nets.add(new FlatNet("one", List.of(pin("one", 0), pin("seed", 1)), 1, false));
                nets.add(new FlatNet("d0", List.of(pin("seed", 2), pin("f0", 0)), 1, false));
            } else {
                nets.add(new FlatNet("d" + stage, List.of(pin("x" + stage, 2), pin("f" + stage, 0)), 1, false));
            }
        }
        components.add(part("address", StandardComponentTypes.COUNTER, Map.of(StandardComponentTypes.WIDTH, 8)));
        components.add(part("pass", StandardComponentTypes.COUNTER, Map.of(StandardComponentTypes.WIDTH, 8)));
        components.add(part("ram", StandardComponentTypes.RAM,
                Map.of(MemoryTypes.WORDS, "256", MemoryTypes.WIDTH, 8)));
        components.add(part("write", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "1")));
        clockPins.add(pin("address", 4));
        clockPins.add(pin("pass", 4));
        clockPins.add(pin("ram", 4));
        nets.add(new FlatNet("clock", clockPins, 1, false));
        nets.add(new FlatNet("address-q", List.of(pin("address", 5), pin("ram", 0)), 8, false));
        nets.add(new FlatNet("carry", List.of(pin("address", 6), pin("pass", 2)), 1, false));
        nets.add(new FlatNet("pass-q", List.of(pin("pass", 5), pin("ram", 1)), 8, false));
        nets.add(new FlatNet("write", List.of(pin("write", 0), pin("ram", 2)), 1, false));
        nets.add(new FlatNet("ram-q", List.of(pin("ram", 5)), 8, false));
        SimulationEngine engine = new SimulationEngine();
        engine.update(new FlatCircuit(components, nets));
        return engine;
    }

    /** Runs the engine in chunks of simulated time until it has run {@code events} events; types now and then. */
    private static long run(SimulationEngine engine, Subject subject, long events) {
        return run(engine, subject, events, CHUNK);
    }

    private static long run(SimulationEngine engine, Subject subject, long events, long chunk) {
        long chunks = 0;
        long start = System.nanoTime();
        while (engine.eventsRun() < events && chunks < 400_000) {
            engine.advance(chunk);
            chunks++;
            if (subject.typeInto() != null && chunks % 25 == 0) {
                engine.apply(new SimulationInput.TypeBytes(subject.typeInto(), new byte[] {(byte) ('a' + chunks % 26)}));
            }
        }
        return System.nanoTime() - start;
    }

    private static long usedHeap() {
        for (int collection = 0; collection < 3; collection++) {
            System.gc();
        }
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static long median(List<Long> values) {
        List<Long> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return sorted.get(sorted.size() / 2);
    }

    private static String millis(long nanos) {
        return String.format("%.2f", nanos / 1e6);
    }

    @Test
    void measure() {
        List<Subject> subjects = List.of(
                new Subject("ram-fill", () -> bundled("ram-fill"), 2_000_000, null),
                new Subject("rom-program", () -> bundled("rom-program"), 2_000_000, null),
                new Subject("accumulator", () -> bundled("accumulator"), 2_000_000, null),
                new Subject("cerradura", () -> bundled("cerradura"), 2_000_000, null),
                new Subject("hola-terminal (typing)", () -> bundled("hola-terminal"), 2_000_000, keyboardId()),
                new Subject("big (" + BIG_STAGES + " stages)", () -> bigCircuit(BIG_STAGES), 1_000_000, null));
        System.out.println("## Per circuit (median of " + REPETITIONS + " runs; heap = retained by the history)\n");
        System.out.println("| circuit | parts/pins/nets | EVENTS_PER_PHOTO | events | photos≈ | est. B/step | heap B/step |"
                + " steps in 64 MB (est.) | steps in 64 MB (heap) | photo ms | rewind EVENT ms (med/max) |"
                + " rewind CYCLE ms (med/max) | forward off ms | forward on ms | slowdown |");
        System.out.println("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|");
        for (Subject subject : subjects) {
            if (subject.name().contains(System.getProperty("vsim.measure.only", ""))) {
                measureSubject(subject);
            }
        }
    }

    private void measureSubject(Subject subject) {
        // warm up the JIT on this circuit
        run(subject.engineSupplier().get(), subject, subject.events() / 4);
        long eventsReached = subject.engineSupplier().get().eventsRun();
        EngineState shape = subject.engineSupplier().get().saveState();
        String shapeText = shape.behaviors().size() + "/" + shape.pins().size() + "/" + shape.nets().size();
        for (int eventsPerPhoto : EVENTS_PER_PHOTO) {
            List<Long> offTimes = new ArrayList<>();
            List<Long> onTimes = new ArrayList<>();
            HistorySummary summary = null;
            long heapPerRun = 0;
            SimulationEngine measured = null;
            for (int repetition = 0; repetition < REPETITIONS; repetition++) {
                SimulationEngine plain = subject.engineSupplier().get();
                offTimes.add(run(plain, subject, subject.events()));
                eventsReached = plain.eventsRun();
                SimulationEngine engine = subject.engineSupplier().get();
                engine.setEventsPerPhoto(eventsPerPhoto);
                long heapBefore = usedHeap();
                engine.setHistoryEnabled(true, LIMIT);
                onTimes.add(run(engine, subject, subject.events()));
                summary = engine.historySummary();
                heapPerRun = usedHeap() - heapBefore;
                measured = engine;
            }
            long onMedian = median(onTimes);
            long offMedian = median(offTimes);
            long photos = Math.max(1, eventsReached / eventsPerPhoto);
            double estimatedPerStep = summary.steps() == 0 ? 0 : (double) summary.bytes() / summary.steps();
            double heapPerStep = summary.steps() == 0 ? 0 : (double) heapPerRun / summary.steps();
            List<Long> eventRewinds = new ArrayList<>();
            List<Long> cycleRewinds = new ArrayList<>();
            sampleRewinds(measured, subject, eventsPerPhoto, eventRewinds, cycleRewinds);
            long photoNanos = photoTime(subject, eventsPerPhoto);
            System.out.println("| " + subject.name() + " | " + shapeText + " | " + eventsPerPhoto + " | " + eventsReached
                    + " | " + photos + " | " + String.format("%.2f (%d steps, %.2f B/event)", estimatedPerStep, summary.steps(),
                    (double) summary.bytes() / Math.max(1, summary.head().orElseThrow().eventsRun()
                            - summary.oldest().orElseThrow().eventsRun())) + " | "
                    + String.format("%.2f", heapPerStep) + " | "
                    + (estimatedPerStep == 0 ? "-" : (long) (SIXTY_FOUR_MEGABYTES / estimatedPerStep)) + " | "
                    + (heapPerStep == 0 ? "-" : (long) (SIXTY_FOUR_MEGABYTES / heapPerStep)) + " | " + millis(photoNanos) + " | "
                    + millis(median(eventRewinds)) + "/" + millis(Collections.max(eventRewinds)) + " | "
                    + millis(median(cycleRewinds)) + "/" + millis(Collections.max(cycleRewinds)) + " | "
                    + millis(offMedian) + " | " + millis(onMedian) + " | "
                    + String.format("%.2fx", (double) onMedian / offMedian) + " |");
        }
    }

    /** Rewinds from random places inside a segment: runs forward a random part of a photo, then times one rewind. */
    private void sampleRewinds(SimulationEngine engine, Subject subject, int eventsPerPhoto, List<Long> eventTimes,
                               List<Long> cycleTimes) {
        Random random = new Random(42);
        for (RewindKind kind : List.of(RewindKind.EVENT, RewindKind.CLOCK_CYCLE)) {
            List<Long> times = kind == RewindKind.EVENT ? eventTimes : cycleTimes;
            for (int sample = 0; sample < REWIND_SAMPLES; sample++) {
                run(engine, subject, engine.eventsRun() + 1 + random.nextInt(eventsPerPhoto));
                long start = System.nanoTime();
                Optional<RewindResult> result = engine.rewind(kind);
                times.add(System.nanoTime() - start);
                if (result.isEmpty()) {
                    throw new IllegalStateException(kind + " has nowhere to go for " + subject.name());
                }
            }
        }
    }

    /** The cost of one photo: the saved state plus its delta against the previous one, median over a run. */
    private long photoTime(Subject subject, int eventsPerPhoto) {
        SimulationEngine engine = subject.engineSupplier().get();
        SimulationHistory history = new SimulationHistory(LIMIT);
        List<Long> times = new ArrayList<>();
        history.start(engine.saveState(), new StepMark(new Position(engine.eventsRun(), engine.now()), 0, 0));
        for (int photo = 0; photo < 25; photo++) {
            run(engine, subject, engine.eventsRun() + eventsPerPhoto);
            long start = System.nanoTime();
            EngineState state = engine.saveState();
            history.record(state, new StepMark(new Position(engine.eventsRun(), engine.now()), 0, photo + 1));
            times.add(System.nanoTime() - start);
        }
        return median(times);
    }

    /** What the per-pin and per-net snapshots weigh in one state of each circuit, against the whole state. */
    @Test
    void measureTheWeightOfPinAndNetSnapshots() {
        System.out.println("\n## Pin and net snapshots in one state (estimated bytes; unchanged ones are shared between photos)\n");
        System.out.println("| circuit | whole state | pins | nets | pins+nets share |");
        System.out.println("|---|---|---|---|---|");
        for (Supplier<SimulationEngine> supplier : List.<Supplier<SimulationEngine>>of(() -> bundled("ram-fill"),
                () -> bundled("hola-terminal"), () -> bigCircuit(BIG_STAGES))) {
            EngineState state = supplier.get().saveState();
            long pins = PinSnapshot.ESTIMATED_BYTES * state.pins().size();
            long nets = NetSnapshot.ESTIMATED_BYTES * state.nets().size();
            System.out.println("| " + state.pins().size() + " pins, " + state.nets().size() + " nets | "
                    + state.estimatedBytes() + " | " + pins + " | " + nets + " | "
                    + String.format("%.0f%%", 100.0 * (pins + nets) / state.estimatedBytes()) + " |");
        }
    }

    /**
     * Forward cost per event by the size of the slices the run is cut into (the UI's thread runs in slices) and by the
     * photo interval: a photo interval that never comes isolates the watcher's per-event cost from the photos' cost.
     */
    @Test
    void measureTheForwardCostBySliceAndPhotoInterval() {
        System.out.println("\n## Forward ns per event (median of " + REPETITIONS + ", off and on interleaved)\n");
        System.out.println("| circuit | slice (time units) | events | off ns/event | on, no photos ns/event |"
                + " on, 10 000 ns/event | on, 100 000 ns/event |");
        System.out.println("|---|---|---|---|---|---|---|");
        List<Subject> subjects = List.of(
                new Subject("accumulator", () -> bundled("accumulator"), 2_000_000, null),
                new Subject("ram-fill", () -> bundled("ram-fill"), 2_000_000, null),
                new Subject("big", () -> bigCircuit(BIG_STAGES), 1_000_000, null));
        for (Subject subject : subjects) {
            run(subject.engineSupplier().get(), subject, subject.events() / 4);
            for (long slice : new long[] {500, 5_000, 50_000}) {
                int[] intervals = {0, Integer.MAX_VALUE / 2, 10_000, 100_000};
                List<List<Long>> nanosPerEvent = new ArrayList<>();
                for (int interval : intervals) {
                    nanosPerEvent.add(new ArrayList<>());
                }
                long events = 0;
                for (int repetition = 0; repetition < REPETITIONS; repetition++) {
                    for (int index = 0; index < intervals.length; index++) {
                        SimulationEngine engine = subject.engineSupplier().get();
                        if (intervals[index] > 0) {
                            engine.setEventsPerPhoto(intervals[index]);
                            engine.setHistoryEnabled(true, LIMIT);
                        }
                        long nanos = run(engine, subject, subject.events(), slice);
                        events = engine.eventsRun();
                        nanosPerEvent.get(index).add(nanos * 1000 / events);
                    }
                }
                System.out.println("| " + subject.name() + " | " + slice + " | " + events + " | "
                        + median(nanosPerEvent.get(0)) / 1000.0 + " | " + median(nanosPerEvent.get(1)) / 1000.0
                        + " | " + median(nanosPerEvent.get(2)) / 1000.0 + " | " + median(nanosPerEvent.get(3)) / 1000.0
                        + " |");
            }
        }
    }
}
