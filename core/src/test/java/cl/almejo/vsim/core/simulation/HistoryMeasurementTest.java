package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.simulation.history.SimulationHistory;
import cl.almejo.vsim.core.simulation.history.StepMark;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;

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
     * A big circuit: a ring of {@code stages} flip-flops whose D is the XOR of two earlier Qs (a pseudo-random ring
     * that never settles), an AND gate per stage hanging on two Qs, and a 256 x 8 RAM written on every clock cycle by
     * an address counter and a pass counter. About 3 x {@code stages} gates and flip-flops.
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
                engine.apply(new SimulationInput.TypeBytes(subject.typeInto(),
                        new byte[] {(byte) ('a' + chunks % 26)}));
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
        System.out.println(
                "| circuit | parts/pins/nets | EVENTS_PER_PHOTO | events | photos≈ | est. B/step | heap B/step |"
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
            System.out.println("| " + subject.name() + " | " + shapeText + " | " + eventsPerPhoto + " | "
                    + eventsReached
                    + " | " + photos + " | "
                    + String.format("%.2f (%d steps, %.2f B/event)", estimatedPerStep, summary.steps(),
                    (double) summary.bytes() / Math.max(1, summary.head().orElseThrow().eventsRun()
                            - summary.oldest().orElseThrow().eventsRun())) + " | "
                    + String.format("%.2f", heapPerStep) + " | "
                    + (estimatedPerStep == 0 ? "-" : (long) (SIXTY_FOUR_MEGABYTES / estimatedPerStep)) + " | "
                    + (heapPerStep == 0 ? "-" : (long) (SIXTY_FOUR_MEGABYTES / heapPerStep)) + " | "
                    + millis(photoNanos) + " | "
                    + millis(median(eventRewinds)) + "/" + millis(Collections.max(eventRewinds)) + " | "
                    + millis(median(cycleRewinds)) + "/" + millis(Collections.max(cycleRewinds)) + " | "
                    + millis(offMedian) + " | " + millis(onMedian) + " | "
                    + String.format("%.2fx", (double) onMedian / offMedian) + " |");
        }
    }

    /**
     * The rewind times that choose the default photo interval: the counter example and the big circuit, at 10 000,
     * 30 000 and 100 000 events per photo, each after a warm-up run.
     */
    @Test
    void measureTheRewindTimeByPhotoInterval() {
        System.out.println(
                "| circuit | events per photo | rewind EVENT ms (med/max) | rewind CYCLE ms (med/max) | load |");
        System.out.println("|---|---|---|---|---|");
        for (Subject subject : List.of(new Subject("counter-4-bits", () -> bundled("counter-4-bits"), 1_000_000, null),
                new Subject("big (" + BIG_STAGES + " stages)", () -> bigCircuit(BIG_STAGES), 1_000_000, null))) {
            run(subject.engineSupplier().get(), subject, subject.events() / 2); // warm up the JIT
            for (int eventsPerPhoto : new int[] {10_000, 30_000, 100_000}) {
                SimulationEngine engine = subject.engineSupplier().get();
                engine.setEventsPerPhoto(eventsPerPhoto);
                engine.setHistoryEnabled(true, LIMIT);
                run(engine, subject, subject.events());
                List<Long> eventRewinds = new ArrayList<>();
                List<Long> cycleRewinds = new ArrayList<>();
                sampleRewinds(engine, subject, eventsPerPhoto, eventRewinds, cycleRewinds);
                System.out.println("| " + subject.name() + " | " + eventsPerPhoto + " | "
                        + millis(median(eventRewinds)) + "/" + millis(Collections.max(eventRewinds)) + " | "
                        + millis(median(cycleRewinds)) + "/" + millis(Collections.max(cycleRewinds)) + " | "
                        + load() + " |");
            }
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

    /**
     * What holding F4 costs, rewind after rewind from the newest position: the time of each of 300 rewinds of one
     * event in a row, in groups of 30 (about one second of key repeat each).
     */
    @Test
    void measureAHeldRewind() {
        for (Subject subject : List.of(new Subject("counter-4-bits", () -> bundled("counter-4-bits"), 200_000, null),
                new Subject("big", () -> bigCircuit(BIG_STAGES), 200_000, null))) {
            SimulationEngine engine = subject.engineSupplier().get();
            engine.setHistoryEnabled(true, LIMIT);
            run(engine, subject, subject.events());
            StringBuilder groups = new StringBuilder();
            List<Long> group = new ArrayList<>();
            for (int rewind = 0; rewind < 300; rewind++) {
                long start = System.nanoTime();
                engine.rewind(RewindKind.EVENT);
                group.add(System.nanoTime() - start);
                if (group.size() == 30) {
                    groups.append(millis(group.stream().mapToLong(Long::longValue).sum() / group.size())).append(' ');
                    group.clear();
                }
            }
            System.out.println(subject.name() + " held F4, mean ms per rewind by groups of 30: " + groups
                    + "(events " + engine.eventsRun() + ")");
            List<Long> joined = new ArrayList<>();
            for (int rewind = 0; rewind < 30; rewind++) {
                long start = System.nanoTime();
                engine.rewind(RewindKind.EVENT, 3);
                joined.add(System.nanoTime() - start);
            }
            System.out.println(subject.name() + " three queued repeats joined, ms per rewind by 3 (median/max): "
                    + millis(median(joined)) + "/" + millis(Collections.max(joined)));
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
        System.out.println(
                "\n## Pin and net snapshots in one state (estimated bytes; unchanged ones are shared between "
                + "photos)\n");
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

    // ---------------------------------------------------------------------------------------------------------------
    // A circuit file given at run time: -PmeasureCircuit=<path> (-PmeasureCycles=<clock cycles>, -PmeasureRepetitions)
    // ---------------------------------------------------------------------------------------------------------------

    private static final long UNLIMITED = 1_500L * 1024 * 1024;

    /** One configuration of the history: {@code eventsPerPhoto} 0 means off. */
    private record Setting(String name, int eventsPerPhoto, long limitBytes) {
    }

    /** What one timed run gave. */
    private record Outcome(long nanos, long cpuNanos, long events, HistorySummary summary, long heapBytes,
            SimulationEngine engine) {
    }

    private static SimulationEngine engineOf(CircuitDocument document) {
        return new ExampleSimulation(document, Map.of()).engine();
    }

    private static long periodOf(CircuitDocument document) {
        for (Component component : document.components()) {
            if (StandardComponentTypes.CLOCK.equals(component.typeId())) {
                return ((Number) component.parameters().get("time-up")).longValue()
                        + ((Number) component.parameters().get("time-down")).longValue();
            }
        }
        throw new IllegalStateException("no clock at the top level of the circuit");
    }

    private static String terminalOf(CircuitDocument document) {
        for (Component component : document.components()) {
            if (StandardComponentTypes.TERMINAL.equals(component.typeId())) {
                return component.id().value();
            }
        }
        return null;
    }

    private static void runCycles(SimulationEngine engine, long period, long cycles) {
        for (long cycle = 0; cycle < cycles; cycle++) {
            engine.advance(period);
        }
    }

    private static String terminalText(SimulationEngine engine, String terminalId) {
        if (terminalId == null) {
            return "(no terminal)";
        }
        return engine.terminal(terminalId).map(terminal -> terminal.screen().frame().text()).orElse("(no screen)");
    }

    private static Outcome timedRun(CircuitDocument document, Setting setting, long period, long cycles) {
        SimulationEngine engine = engineOf(document);
        long heapBefore = 0;
        if (setting.eventsPerPhoto() > 0) {
            engine.setEventsPerPhoto(setting.eventsPerPhoto());
            heapBefore = usedHeap();
            engine.setHistoryEnabled(true, setting.limitBytes());
        }
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        long cpuStart = threads.getCurrentThreadCpuTime();
        long start = System.nanoTime();
        runCycles(engine, period, cycles);
        long nanos = System.nanoTime() - start;
        long cpuNanos = threads.getCurrentThreadCpuTime() - cpuStart;
        HistorySummary summary = engine.historySummary();
        long heap = setting.eventsPerPhoto() > 0 ? usedHeap() - heapBefore : 0;
        return new Outcome(nanos, cpuNanos, engine.eventsRun(), summary, heap, engine);
    }

    private static String load() {
        return System.getProperty("vsim.measure.circuit", "");
    }

    /**
     * Measures a circuit file given at run time ({@code -PmeasureCircuit=path}; skipped without it): the same span of
     * clock cycles with the history off and on (a photo every 1 000, 10 000 and 100 000 events, with 64 MB and with
     * a limit nothing reaches), interleaved and repeated; then the rewind times and a determinism check (the same
     * Terminal text and net values with the history on or off, and after rewinding some cycles and running them
     * again). The file is only read: it is not part of the repository.
     */
    @Test
    void measureACircuitFileGivenAtRunTime() throws Exception {
        Assumptions.assumeTrue(!load().isEmpty(), "no -PmeasureCircuit given");
        CircuitDocument document = new CircuitFormat(StandardComponentTypes.registry())
                .read(Files.readString(Path.of(load())));
        long period = periodOf(document);
        String terminalId = terminalOf(document);
        long cycles = Long.getLong("vsim.measure.cycles", 1_000);
        int repetitions = Integer.getInteger("vsim.measure.repetitions", 3);
        long rewindCycles = Long.getLong("vsim.measure.rewindCycles", 100);
        System.out.println("load at start: " + Files.readString(Path.of("/proc/loadavg")).trim());
        List<Setting> settings = List.of(new Setting("off", 0, 0),
                new Setting("1 000 / 64 MB", 1_000, SIXTY_FOUR_MEGABYTES),
                new Setting("10 000 / 64 MB", 10_000, SIXTY_FOUR_MEGABYTES),
                new Setting("100 000 / 64 MB", 100_000, SIXTY_FOUR_MEGABYTES),
                new Setting("1 000 / unlimited", 1_000, UNLIMITED),
                new Setting("10 000 / unlimited", 10_000, UNLIMITED),
                new Setting("100 000 / unlimited", 100_000, UNLIMITED));
        SimulationEngine shape = engineOf(document);
        EngineState shapeState = shape.saveState();
        System.out.println("circuit: " + shapeState.behaviors().size() + " parts, " + shapeState.pins().size()
                + " pins, " + shapeState.nets().size() + " nets; clock period " + period + " time units; terminal "
                + (terminalId == null ? "none" : "yes"));
        // warm-up: the JIT sees both the plain and the history paths
        timedRun(document, settings.get(0), period, Math.max(20, cycles / 5));
        timedRun(document, settings.get(2), period, Math.max(20, cycles / 5));
        List<List<Outcome>> outcomes = new ArrayList<>();
        List<List<String>> loads = new ArrayList<>();
        for (Setting setting : settings) {
            outcomes.add(new ArrayList<>());
            loads.add(new ArrayList<>());
        }
        for (int repetition = 0; repetition < repetitions; repetition++) {
            for (int index = 0; index < settings.size(); index++) {
                String before = Files.readString(Path.of("/proc/loadavg")).split(" ")[0];
                Outcome outcome = timedRun(document, settings.get(index), period, cycles);
                outcomes.get(index).add(outcome);
                loads.get(index).add(before + ">" + Files.readString(Path.of("/proc/loadavg")).split(" ")[0]);
                System.out.println("  run " + (repetition + 1) + " " + settings.get(index).name() + ": "
                        + millis(outcome.nanos()) + " ms wall, " + millis(outcome.cpuNanos()) + " ms cpu, "
                        + outcome.events() + " events, load " + loads.get(index)
                        .get(repetition));
                if (repetition < repetitions - 1) {
                    outcomes.get(index)
                            .set(repetition, new Outcome(outcome.nanos(), outcome.cpuNanos(), outcome.events(),
                            outcome.summary(), outcome.heapBytes(), null));
                }
            }
        }
        printCircuitTables(settings, outcomes, period, cycles, document);
        System.out.println("load at end: " + Files.readString(Path.of("/proc/loadavg")).trim());
        checkDeterminism(document, period, cycles, rewindCycles, terminalId);
        long firstOutput = firstOutputCycle(document, period, cycles, terminalId);
        if (firstOutput >= 0) {
            System.out.println("\n(the Terminal first shows text after " + firstOutput + " cycles; checking again "
                    + "while it is being written)");
            checkDeterminism(document, period, firstOutput + 40, rewindCycles, terminalId);
        }
    }

    /** The first cycle after which the Terminal shows something, or -1. */
    private static long firstOutputCycle(CircuitDocument document, long period, long cycles, String terminalId) {
        SimulationEngine engine = engineOf(document);
        for (long cycle = 1; cycle <= cycles && terminalId != null; cycle++) {
            engine.advance(period);
            if (!terminalText(engine, terminalId).isBlank()) {
                return cycle;
            }
        }
        return -1;
    }

    private void printCircuitTables(List<Setting> settings, List<List<Outcome>> outcomes, long period, long cycles,
                                    CircuitDocument document) {
        long events = outcomes.get(0).get(0).events();
        System.out.println("\n## Circuit file: " + cycles + " clock cycles = " + cycles * period + " time units, "
                + events + " events with the history off (median of " + outcomes.get(0).size() + " runs)\n");
        System.out.println(
                "| configuration | wall ms | events/s (wall) | wall slowdown | cpu ms | cpu slowdown | history bytes | "
                + "B/event | steps kept |"
                + " heap bytes | photo ms med/max | rewind EVENT ms med/max | rewind CYCLE ms med/max |");
        System.out.println("|---|---|---|---|---|---|---|---|---|---|---|---|---|---|");
        long offMedian = median(outcomes.get(0).stream().map(Outcome::nanos).toList());
        long offCpuMedian = median(outcomes.get(0).stream().map(Outcome::cpuNanos).toList());
        for (int index = 0; index < settings.size(); index++) {
            Setting setting = settings.get(index);
            List<Outcome> runs = outcomes.get(index);
            long nanos = median(runs.stream().map(Outcome::nanos).toList());
            long cpuNanos = median(runs.stream().map(Outcome::cpuNanos).toList());
            Outcome last = runs.get(runs.size() - 1);
            double eventsPerSecond = last.events() / (nanos / 1e9);
            if (setting.eventsPerPhoto() == 0) {
                System.out.println("| " + setting.name() + " | " + millis(nanos) + " | "
                        + String.format("%.0f", eventsPerSecond) + " | 1.00x | " + millis(cpuNanos)
                        + " | 1.00x | - | - | - | - | - | - | - |");
                continue;
            }
            List<Long> eventRewinds = new ArrayList<>();
            List<Long> cycleRewinds = new ArrayList<>();
            sampleRewinds(last.engine(), new Subject("file", () -> null, events, null), setting.eventsPerPhoto(),
                    eventRewinds, cycleRewinds);
            List<Long> photoTimes = photoTimes(document, setting.eventsPerPhoto(), period);
            HistorySummary summary = last.summary();
            System.out.println("| " + setting.name() + " | " + millis(nanos) + " | "
                    + String.format("%.0f", eventsPerSecond) + " | "
                    + String.format("%.2fx", (double) nanos / offMedian) + " | " + millis(cpuNanos) + " | "
                    + String.format("%.2fx", (double) cpuNanos / offCpuMedian) + " | " + summary.bytes() + " | "
                    + String.format("%.1f",
                    (double) summary.bytes() / Math.max(1, summary.head().orElseThrow().eventsRun()
                            - summary.oldest().orElseThrow().eventsRun())) + " | "
                    + summary.steps() + " | " + last.heapBytes() + " | " + millis(median(photoTimes)) + "/"
                    + millis(Collections.max(photoTimes)) + " | " + millis(median(eventRewinds)) + "/"
                    + millis(Collections.max(eventRewinds)) + " | " + millis(median(cycleRewinds)) + "/"
                    + millis(Collections.max(cycleRewinds)) + " |");
            System.out.println("    (photos taken about " + Math.max(1, last.events() / setting.eventsPerPhoto())
                    + "; kept summary: oldest " + summary.oldest().map(Position::eventsRun).orElse(-1L)
                    + " head " + summary.head().map(Position::eventsRun).orElse(-1L) + ")");
        }
    }

    /** Time of {@code saveState} plus the delta, for 20 photos taken along a fresh run. */
    private static List<Long> photoTimes(CircuitDocument document, int eventsPerPhoto, long period) {
        SimulationEngine engine = engineOf(document);
        SimulationHistory history = new SimulationHistory(UNLIMITED);
        List<Long> times = new ArrayList<>();
        history.start(engine.saveState(), new StepMark(new Position(engine.eventsRun(), engine.now()), 0, 0));
        for (int photo = 0; photo < 20; photo++) {
            long target = engine.eventsRun() + eventsPerPhoto;
            while (engine.eventsRun() < target) {
                engine.advance(period / 20);
            }
            long start = System.nanoTime();
            EngineState state = engine.saveState();
            history.record(state, new StepMark(new Position(engine.eventsRun(), engine.now()), 0, photo + 1));
            times.add(System.nanoTime() - start);
        }
        return times;
    }

    private static void checkDeterminism(CircuitDocument document, long period, long cycles, long rewindCycles,
                                         String terminalId) {
        System.out.println("\n## Determinism\n");
        SimulationEngine off = engineOf(document);
        runCycles(off, period, cycles);
        SimulationEngine on = engineOf(document);
        on.setHistoryEnabled(true, SIXTY_FOUR_MEGABYTES);
        runCycles(on, period, cycles);
        String textOff = terminalText(off, terminalId);
        System.out.println("- terminal text, history off:\n```\n" + textOff + "\n```");
        System.out.println("- terminal text equal off/on: " + textOff.equals(terminalText(on, terminalId))
                + "; events equal: " + (off.eventsRun() == on.eventsRun()) + " (" + off.eventsRun()
                + "); net values equal: "
                + off.snapshot().netValues().equals(on.snapshot().netValues()));
        long reached = on.now();
        long eventsReached = on.eventsRun();
        int rewound = 0;
        for (long cycle = 0; cycle < rewindCycles; cycle++) {
            if (on.rewind(RewindKind.CLOCK_CYCLE).isPresent()) {
                rewound++;
            }
        }
        System.out.println("- rewound " + rewound + " clock cycles: time " + on.now() + " (from " + reached
                + "), events "
                + on.eventsRun() + " (from " + eventsReached + ")");
        System.out.println("- terminal text after the rewind:\n```\n" + terminalText(on, terminalId) + "\n```");
        on.runUntil(reached);
        System.out.println("- after running forward again to time " + on.now() + ": events " + on.eventsRun()
                + " (equal: " + (on.eventsRun() == eventsReached) + "); terminal text equal to the straight run: "
                + textOff.equals(terminalText(on, terminalId)) + "; net values equal to the straight run: "
                + off.snapshot().netValues().equals(on.snapshot().netValues()));
    }
}
