package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The buttons ▶| and |◀ of a CPU part (spec 2026-12-23-botones-cpu-design §2, §3, §5): the instruction search, on a CPU
 * that only says how many instructions it has begun ({@link TestCpu}) and on the Game Boy core.
 */
class InstructionSearchTest {

    private static final long MILLISECOND = 1_000_000L;
    private static final long LIMIT = 64L * 1024 * 1024;
    private static final long BUDGET = 1_000_000;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();
    private static final InstructionRequest NEXT = new InstructionRequest("cpu", "Núcleo", false);
    private static final InstructionRequest PREVIOUS = new InstructionRequest("cpu", "Núcleo", true);
    /** Instructions of one to six cycles, and one very long one, as a HALT waiting. */
    private static final int[] LENGTHS = {1, 3, 40, 2, 6};

    private final AtomicLong nanos = new AtomicLong();
    private final SimulationEngine engine = new SimulationEngine();
    private final SimulationThread thread = new SimulationThread(engine, () -> nanos.addAndGet(MILLISECOND));

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId).specializedFor(parameters), parameters);
    }

    private static FlatComponent clock(String id, int half) {
        return part(id, StandardComponentTypes.CLOCK, Map.of("time-up", half, "time-down", half));
    }

    private static FlatNet net(String id, FlatPinRef... pins) {
        return new FlatNet(id, List.of(pins), 1, false);
    }

    private static FlatCircuit cpuOnAClock(FlatComponent cpu) {
        return new FlatCircuit(List.of(clock("k", 5), cpu),
                List.of(net("clk", new FlatPinRef("k", 0), new FlatPinRef(cpu.id(), 0))));
    }

    private static FlatCircuit circuit() {
        return cpuOnAClock(TestCpu.of("cpu", 0, LENGTHS));
    }

    private void paused(FlatCircuit circuit) {
        thread.update(circuit, Map.of("clk", "clk"));
        thread.pause();
        thread.tick();
    }

    private void pausedWithHistory(FlatCircuit circuit) {
        thread.setHistory(true, new HistoryLimits(LIMIT, 50));
        paused(circuit);
    }

    private void edges(int count) {
        for (int edge = 0; edge < count; edge++) {
            thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
        }
        thread.tick();
    }

    private void tickUntilItEnds() {
        thread.tick();
        for (int tick = 0; tick < 5_000 && thread.netChangeProgress().isPresent(); tick++) {
            thread.tick();
        }
        assertThat(thread.netChangeProgress()).isEmpty();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(thread.latestSnapshot().time()).isEqualTo(engine.now());
    }

    private void search(ChangeRequest request) {
        thread.searchNetChange(request);
        tickUntilItEnds();
    }

    private Outcome outcome() {
        return thread.latestNetChange().orElseThrow().outcome();
    }

    private InstructionProgress progress() {
        return engine.instructionProgress("cpu").orElseThrow();
    }

    /** One instant of a run by clock edges: what the CPU said after it. */
    private record Edge(long time, long begun) {
    }

    /** The clock edges of {@code circuit} stepped one by one on its own engine: what a search must agree with. */
    private static List<Edge> steppedByClock(FlatCircuit circuit, String cpu, int count) {
        SimulationEngine reference = new SimulationEngine();
        reference.update(circuit);
        List<Edge> edges = new ArrayList<>();
        for (int edge = 0; edge < count; edge++) {
            reference.advanceToNextClockEdge(ClockEdgeMode.ANY);
            edges.add(new Edge(reference.now(), reference.instructionProgress(cpu).orElseThrow().begun()));
        }
        return edges;
    }

    /** The time the CPU began its instruction number {@code number}. */
    private static long beginningOf(long number) {
        return beginningOf(circuit(), "cpu", number);
    }

    private static long beginningOf(FlatCircuit circuit, String cpu, long number) {
        return steppedByClock(circuit, cpu, 400).stream().filter(edge -> edge.begun() == number).findFirst()
                .orElseThrow().time();
    }

    // ---- forward

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 10, 30, 101})
    void forwardPausesOnTheFirstCycleOfTheNextInstructionAsSteppingByClockWould(int half) {
        paused(circuit());
        edges(half);
        long begun = progress().begun();

        search(NEXT);

        assertThat(outcome()).isEqualTo(Outcome.FOUND);
        assertThat(progress()).isEqualTo(new InstructionProgress(begun + 1, true, false));
        assertThat(thread.latestSnapshot().time()).isEqualTo(beginningOf(begun + 1));
        assertThat(thread.latestStep().orElseThrow().result().time()).isEqualTo(engine.now());
    }

    @Test
    void forwardWhileRunningEndsTheRunAndPausesOnTheNextInstruction() {
        paused(circuit());
        thread.resume();
        for (int tick = 0; tick < 5; tick++) {
            nanos.addAndGet(20 * MILLISECOND);
            thread.tick();
        }

        search(NEXT);

        assertThat(outcome()).isEqualTo(Outcome.FOUND);
        assertThat(progress().beganAtLastEdge()).isTrue();
        assertThat(thread.latestSnapshot().time()).isEqualTo(beginningOf(progress().begun()));
    }

    @Test
    void aWireSearchIsStillIgnoredWhileRunning() {
        paused(circuit());
        thread.resume();
        thread.tick();

        thread.searchNetChange(new NetChangeRequest("clk", "reloj", false));
        thread.tick();

        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(thread.netChangeProgress()).isEmpty();
    }

    @Test
    void aPartThatIsNoCpuIsNotSearched() {
        paused(circuit());
        thread.resume();

        thread.searchNetChange(new InstructionRequest("k", "reloj", false));
        thread.tick();

        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(thread.netChangeProgress()).isEmpty();
    }

    // ---- backward

    /** Half edges after which |◀ goes back, and the instruction it lands on. */
    private long backFrom(int halfEdges) {
        pausedWithHistory(circuit());
        edges(halfEdges);
        InstructionProgress before = progress();
        long wanted = before.beganAtLastEdge() ? before.begun() - 1 : before.begun();

        search(PREVIOUS);

        assertThat(outcome()).isEqualTo(Outcome.FOUND);
        assertThat(progress()).isEqualTo(new InstructionProgress(wanted, true, false));
        assertThat(thread.latestSnapshot().time()).isEqualTo(beginningOf(wanted));
        return wanted;
    }

    @Test
    void backwardFromTheFirstCycleGoesToThePreviousInstruction() {
        // rising edges are the odd steps: instruction 2 begins at cycle 2 of the program, its first one being 1
        assertThat(backFrom(3)).isEqualTo(1);
    }

    @Test
    void backwardHalfAClockLaterStillGoesToThePreviousInstruction() {
        assertThat(backFrom(4)).isEqualTo(1);
    }

    @Test
    void backwardFromTheMiddleGoesToItsOwnFirstCycle() {
        assertThat(backFrom(5)).isEqualTo(2);
    }

    @Test
    void backwardFromInsideALongWaitGoesToWhereItBegan() {
        assertThat(backFrom(61)).isEqualTo(3);
    }

    @Test
    void backwardAtTheOldestBeginningDoesNotMove() {
        pausedWithHistory(circuit());
        edges(2); // instruction 1 began at the last edge and none is before it
        long time = thread.latestSnapshot().time();

        search(PREVIOUS);

        assertThat(outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(thread.latestSnapshot().time()).isEqualTo(time);
        assertThat(progress().begun()).isEqualTo(1);
    }

    @Test
    void backwardThenForwardGivesTheSameStates() {
        pausedWithHistory(circuit());
        edges(101);
        search(NEXT);
        InstructionProgress there = progress();
        long time = engine.now();

        search(PREVIOUS);
        search(PREVIOUS);
        search(NEXT);
        search(NEXT);

        assertThat(progress()).isEqualTo(there);
        assertThat(engine.now()).isEqualTo(time);
    }

    @Test
    void backwardWhileRunningPausesAndGoesBack() {
        pausedWithHistory(circuit());
        thread.resume();
        for (int tick = 0; tick < 20; tick++) {
            nanos.addAndGet(20 * MILLISECOND);
            thread.tick();
        }
        long begun = progress().begun();

        search(PREVIOUS);

        assertThat(outcome()).isEqualTo(Outcome.FOUND);
        assertThat(progress().begun()).isBetween(begun - 1, begun + 1);
        assertThat(progress().beganAtLastEdge()).isTrue();
    }

    @Test
    void backwardWithoutHistoryIsIgnoredAndTheRunGoesOn() {
        paused(circuit());
        thread.resume();
        thread.tick();

        thread.searchNetChange(PREVIOUS);
        thread.tick();

        assertThat(thread.latestSnapshot().running()).isTrue();
    }

    // ---- two CPUs

    @Test
    void eachOfTwoCpusFollowsItsOwnInstructions() {
        FlatCircuit two = new FlatCircuit(
                List.of(clock("k", 5), clock("j", 7), TestCpu.of("cpu", 0, 3, 2), TestCpu.of("other", 0, 5)),
                List.of(net("clk", new FlatPinRef("k", 0), new FlatPinRef("cpu", 0)),
                        net("other-clk", new FlatPinRef("j", 0), new FlatPinRef("other", 0))));
        pausedWithHistory(two);

        search(new InstructionRequest("other", "segundo", false));
        search(new InstructionRequest("other", "segundo", false));

        assertThat(engine.instructionProgress("other").orElseThrow().begun()).isEqualTo(2);
        assertThat(engine.now()).isEqualTo(timeOfTheSecondOfTheOther(two));
        search(NEXT);
        assertThat(progress().beganAtLastEdge()).isTrue();
    }

    private static long timeOfTheSecondOfTheOther(FlatCircuit two) {
        SimulationEngine reference = new SimulationEngine();
        reference.update(two);
        while (reference.instructionProgress("other").orElseThrow().begun() < 2) {
            reference.advanceToNextEvent();
        }
        return reference.now();
    }

    // ---- ends

    @Test
    void aCpuThatStopsByAProblemEndsTheSearch() {
        paused(cpuOnAClock(TestCpu.of("cpu", 2, 2)));
        search(NEXT);
        search(NEXT);

        search(NEXT);

        assertThat(outcome()).isEqualTo(Outcome.CPU_STOPPED);
        assertThat(progress()).isEqualTo(new InstructionProgress(2, false, true));
        long time = engine.now();
        search(NEXT);
        assertThat(outcome()).isEqualTo(Outcome.CPU_STOPPED);
        assertThat(engine.now()).isEqualTo(time);
    }

    @Test
    void aBreakpointEndsIt() {
        FlatCircuit circuit = new FlatCircuit(
                List.of(clock("k", 5), TestCpu.of("cpu", 0, 100),
                        ScriptedSource.of("x", Value.ZERO, List.of(72L))),
                List.of(net("clk", new FlatPinRef("k", 0), new FlatPinRef("cpu", 0))));
        paused(circuit);
        search(NEXT);

        search(NEXT);

        assertThat(outcome()).isEqualTo(Outcome.PAUSED);
        assertThat(thread.latestSnapshot().time()).isEqualTo(72);
    }

    @Test
    void withoutAClockNothingCanHappen() {
        FlatCircuit circuit = new FlatCircuit(
                List.of(part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                        TestCpu.of("cpu", 0, 2)),
                List.of(net("clk", new FlatPinRef("s", 0), new FlatPinRef("cpu", 0))));
        paused(circuit);

        search(NEXT);

        assertThat(outcome()).isEqualTo(Outcome.STABLE);
    }

    @Test
    void theLimitOfInstantsEndsItWhereItGot() {
        engine.update(cpuOnAClock(TestCpu.of("cpu", 0, 100)));
        NetChangeSearch search = new NetChangeSearch(engine, 6);
        search.start(NEXT);
        search.advance(() -> true);
        search.start(NEXT);

        search.advance(() -> true);

        assertThat(search.latestReport().orElseThrow().outcome()).isEqualTo(Outcome.LIMIT);
    }

    private void looking(ChangeRequest request) {
        thread.searchNetChange(request);
        thread.tick();
        thread.tick();
        assertThat(thread.netChangeProgress()).isPresent();
    }

    private void pausedInALongInstruction() {
        pausedWithHistory(cpuOnAClock(TestCpu.of("cpu", 0, 500)));
        edges(3);
    }

    @Test
    void stoppedByTheUserItStaysForwardAndGoesBackBackward() {
        pausedInALongInstruction();
        long time = engine.now();
        looking(NEXT);
        thread.stopNetChangeSearch(NEXT);
        tickUntilItEnds();
        assertThat(outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(engine.now()).isGreaterThan(time);

        edges(900);
        time = engine.now();
        looking(PREVIOUS);
        thread.stopNetChangeSearch(PREVIOUS);
        tickUntilItEnds();
        assertThat(outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(engine.now()).isEqualTo(time);
    }

    @Test
    void playDuringASearchLeavesItRunning() {
        pausedInALongInstruction();
        looking(NEXT);

        thread.resume();
        thread.tick();

        assertThat(outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(thread.netChangeProgress()).isEmpty();
        assertThat(thread.latestSnapshot().running()).isTrue();
    }

    @Test
    void anEditEndsIt() {
        pausedInALongInstruction();
        looking(NEXT);

        thread.update(cpuOnAClock(TestCpu.of("cpu", 0, 3)));
        tickUntilItEnds();

        assertThat(outcome()).isEqualTo(Outcome.STOPPED);
    }

    // ---- the Game Boy core

    /** The core on a clock, DI held at {@code opcode}: an endless run of that instruction. */
    private void coreRunning(int opcode) {
        FlatComponent core = part("cpu", StandardComponentTypes.GAME_BOY_CORE, Map.of());
        FlatComponent data = part("di", InterfacePins.INPUT_PIN, Map.of("value", "0", InterfacePins.WIDTH, 8));
        FlatCircuit circuit = new FlatCircuit(List.of(clock("k", 5), core, data),
                List.of(net("clk", new FlatPinRef("k", 0),
                        new FlatPinRef("cpu", core.type().pinIndexOf("CLK").orElseThrow())),
                        new FlatNet("data", List.of(new FlatPinRef("di", 0),
                                new FlatPinRef("cpu", core.type().pinIndexOf("DI").orElseThrow())), 8, false)));
        pausedWithHistory(circuit);
        thread.setInputs(Map.of("di", Value.of(8, opcode)));
        thread.tick();
    }

    @Test
    void theCoreGoesForwardAndBackByItsFourCycleInstructions() {
        coreRunning(0xC3); // JP C3C3: four cycles
        search(NEXT);
        long first = engine.now();
        search(NEXT);
        long second = engine.now();
        assertThat(second - first).isEqualTo(4 * 10);

        edges(3);
        search(PREVIOUS);
        assertThat(engine.now()).isEqualTo(second);
        search(PREVIOUS);
        assertThat(engine.now()).isEqualTo(first);
        assertThat(progress()).isEqualTo(new InstructionProgress(1, true, false));
        search(PREVIOUS);
        assertThat(outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
    }
}
