package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterProfiles;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.TerminalTypes;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.ScriptedSource.Drive;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Hasta que cambie un cable» through the simulation thread (spec 2026-12-16-hasta-que-cambie-un-cable-design §3.3,
 * §3.4, §4.1): a search is done in slices, nothing of the past it looks at is ever published, and whatever ends it
 * leaves the simulation paused with nothing going on.
 */
class SimulationThreadNetChangeTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final long MILLISECOND = 1_000_000L;
    private static final long BUDGET = 1_000_000;
    /** The instants lived before looking back: many slices' worth. */
    private static final long LIVED = 2_000;
    private static final int EVENTS_PER_PHOTO = 300;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();
    private static final NetChangeRequest NEXT = new NetChangeRequest("d", "Lleno", false);
    private static final NetChangeRequest PREVIOUS = new NetChangeRequest("d", "Lleno", true);

    /** Every reading of this clock moves it one millisecond on, so a tick's budget is a few instants. */
    private final AtomicLong nanos = new AtomicLong();
    private final SimulationEngine engine = new SimulationEngine();
    private final SimulationThread thread = new SimulationThread(engine, () -> nanos.addAndGet(MILLISECOND));

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId).specializedFor(parameters), parameters);
    }

    private static FlatNet net(String id, FlatPinRef... pins) {
        return new FlatNet(id, List.of(pins), 1, false);
    }

    private static FlatComponent switchAtZero(String id) {
        return part(id, StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0"));
    }

    /** Clock k changes net n at every unit; switches s and r are alone on nets d and r. */
    private static List<FlatComponent> clockAndSwitches() {
        return List.of(part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 1, "time-down", 1)),
                switchAtZero("s"), switchAtZero("r"));
    }

    private static List<FlatNet> theirNets() {
        return List.of(net("n", new FlatPinRef("k", 0)), net("d", new FlatPinRef("s", 0)),
                net("r", new FlatPinRef("r", 0)));
    }

    private static FlatCircuit circuit() {
        return new FlatCircuit(clockAndSwitches(), theirNets());
    }

    private void paused(FlatCircuit circuit) {
        thread.update(circuit, Map.of("n", "n", "d", "d"));
        thread.pause();
        thread.tick();
    }

    private void pausedWithHistory(FlatCircuit circuit, long lived) {
        thread.setHistory(true, new HistoryLimits(LIMIT, EVENTS_PER_PHOTO));
        paused(circuit);
        thread.stepWithin(lived, BUDGET);
        thread.tick();
    }

    private void ticks(int count) {
        for (int tick = 0; tick < count; tick++) {
            thread.tick();
        }
    }

    private void tickUntilItEnds() {
        thread.tick();
        for (int tick = 0; tick < 5_000 && thread.netChangeProgress().isPresent(); tick++) {
            thread.tick();
        }
        assertNothingGoesOn();
    }

    private void assertNothingGoesOn() {
        assertThat(thread.netChangeProgress()).isEmpty();
        assertThat(thread.latestSnapshot().running()).isFalse();
        long time = thread.latestSnapshot().time();
        long position = engine.eventsRun();
        ticks(3);
        assertThat(thread.latestSnapshot().time()).isEqualTo(time).isEqualTo(engine.now());
        assertThat(engine.eventsRun()).isEqualTo(position);
        assertThat(thread.saturated()).isFalse();
    }

    private void lookingBack() {
        pausedWithHistory(circuit(), LIVED);
        thread.searchNetChange(PREVIOUS);
        ticks(5);
        assertThat(thread.netChangeProgress()).isPresent();
        assertThat(engine.now()).as("the engine is in the past").isNotEqualTo(LIVED);
    }

    private void lookingForward() {
        paused(circuit());
        thread.searchNetChange(NEXT);
        ticks(3);
        assertThat(thread.netChangeProgress()).isPresent();
    }

    private NetChangeReport report() {
        return thread.latestNetChange().orElseThrow();
    }

    // ---- forward

    @Test
    void aLongSearchForwardRunsInSlicesAndItsTimeMoves() {
        paused(circuit());

        thread.searchNetChange(NEXT);
        thread.tick();

        long reached = thread.latestSnapshot().time();
        assertThat(reached).isBetween(1L, 20L);
        assertThat(thread.latestSnapshot().running()).as("«Pausar» is at hand").isTrue();
        assertThat(thread.latestPendingComponents()).isEmpty();
        assertThat(thread.netChangeProgress()).contains(new NetChangeProgress(NEXT, reached));
        assertThat(thread.latestNetChange()).isEmpty();
        assertThat(thread.saturated()).as("it goes on at once").isTrue();
        thread.tick();
        assertThat(thread.latestSnapshot().time()).isGreaterThan(reached);
    }

    @Test
    void aClickOnAnotherWireIsAppliedAndTheSearchGoesOnAndOneThatChangesItEndsIt() {
        lookingForward();

        thread.interact("r");
        thread.tick();
        assertThat(thread.latestSnapshot().netValues()).containsEntry("r", Value.ONE);
        assertThat(thread.netChangeProgress()).isPresent();
        thread.interact("s");
        thread.interact("s"); // served once it ended: the search stops at the first
        thread.tick();

        assertNothingGoesOn();
        assertThat(report().outcome()).isEqualTo(Outcome.FOUND);
        assertThat(report().after()).isEqualTo(Value.ONE);
        assertThat(thread.latestSnapshot().netValues()).containsEntry("d", Value.ZERO);
    }

    @Test
    void theAisInputsAreAppliedMeanwhileToo() {
        lookingForward();

        CompletableFuture<RequestReport> other = thread.setInputsWithin(
                List.of(new InputAssignment("r", Value.ONE)), BUDGET);
        thread.tick();
        assertThat(other.join().status()).isEqualTo(RequestReport.Status.COMPLETED);
        assertThat(other.join().snapshot().running()).isTrue();
        assertThat(thread.netChangeProgress()).isPresent();
        thread.setInputsWithin(List.of(new InputAssignment("s", Value.ONE)), BUDGET);
        thread.tick();

        assertNothingGoesOn();
        assertThat(report().outcome()).isEqualTo(Outcome.FOUND);
    }

    @Test
    void anEditEndsItWhereItGotAndThenApplies() {
        lookingForward();
        long reached = thread.latestSnapshot().time();

        thread.update(new FlatCircuit(List.of(switchAtZero("s")), List.of(net("d", new FlatPinRef("s", 0)))));
        thread.tick();

        assertNothingGoesOn();
        assertThat(report().outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(report().time()).isEqualTo(reached).isEqualTo(thread.latestSnapshot().time());
        assertThat(thread.latestSnapshot().netValues()).doesNotContainKey("n");
    }

    @Test
    void whatItFoundIsPublishedWithItsStepAndNothingIsWhenItDidNotMove() {
        paused(new FlatCircuit(List.of(ScriptedSource.of("x", Value.ZERO, List.of(), new Drive(7, Value.ONE))),
                List.of(net("d", new FlatPinRef("x", 0)))));

        thread.searchNetChange(NEXT);
        tickUntilItEnds();
        assertThat(report().outcome()).isEqualTo(Outcome.FOUND);
        StepReport step = thread.latestStep().orElseThrow();
        assertThat(step.result().fromTime()).isZero();
        assertThat(step.result().time()).isEqualTo(7);
        assertThat(step.result().changedNets()).containsExactly("d");

        thread.searchNetChange(NEXT);
        tickUntilItEnds();
        assertThat(report().outcome()).isEqualTo(Outcome.STABLE);
        assertThat(thread.latestStep()).as("it did not move: no new step").contains(step);
    }

    @Test
    void aPartThatPausesEndsItWithItsNotice() {
        paused(new FlatCircuit(List.of(ScriptedSource.of("x", Value.ZERO, List.of(5L), new Drive(7, Value.ONE))),
                List.of(net("d", new FlatPinRef("x", 0)))));

        thread.searchNetChange(NEXT);
        tickUntilItEnds();

        assertThat(report().outcome()).isEqualTo(Outcome.PAUSED);
        assertThat(thread.latestPauseNotice().orElseThrow().time()).isEqualTo(5);
        assertThat(thread.latestSnapshot().time()).isEqualTo(5);
    }

    @Test
    void aPauseAskedBecauseOfAnInputGivenMeanwhileEndsItToo() {
        ComponentType pausing = new ComponentType("test-pausing", ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("in", 0, 1)), List.of(), parameters -> new Behavior() {
                    @Override
                    public void initialize(BehaviorContext context) {
                        // it waits for its input
                    }

                    @Override
                    public void inputChanged(BehaviorContext context, int pinIndex) {
                        if (context.input(0).equals(Value.ONE)) {
                            context.requestPause("test.pause", List.of());
                        }
                    }
                });
        List<FlatComponent> parts = new ArrayList<>(clockAndSwitches());
        parts.add(new FlatComponent("p", pausing, Map.of()));
        paused(new FlatCircuit(parts, List.of(net("n", new FlatPinRef("k", 0)), net("d", new FlatPinRef("s", 0)),
                net("r", new FlatPinRef("r", 0), new FlatPinRef("p", 0)))));
        for (boolean fromTheAi : List.of(false, true)) {
            thread.setInputs(Map.of("r", Value.ZERO));
            thread.searchNetChange(NEXT);
            ticks(2);
            assertThat(thread.netChangeProgress()).isPresent();

            if (fromTheAi) {
                thread.setInputsWithin(List.of(new InputAssignment("r", Value.ONE)), BUDGET);
            } else {
                thread.interact("r");
            }
            thread.tick();

            assertNothingGoesOn();
            assertThat(report().outcome()).isEqualTo(Outcome.PAUSED);
            assertThat(thread.latestPauseNotice()).isPresent();
        }
    }

    // ---- backward

    /** The clock and switches, a RAM and a Terminal, both written from input pins. */
    private static FlatCircuit circuitWithScreens() {
        List<FlatComponent> parts = new ArrayList<>(clockAndSwitches());
        List<FlatNet> nets = new ArrayList<>(theirNets());
        Map<String, Object> words = Map.of(MemoryTypes.WORDS, "16");
        addWithInputs(part("ram", StandardComponentTypes.RAM, words), List.of("A", "D", "WE", "CS", "CLK"), parts,
                nets);
        Map<String, Object> screen = ParameterProfiles.apply(STANDARD.require(StandardComponentTypes.TERMINAL),
                Map.of(TerminalTypes.ROWS, 2, TerminalTypes.COLUMNS, 10), TerminalTypes.PROFILE_VT);
        addWithInputs(part("tty", StandardComponentTypes.TERMINAL, screen), List.of("D", "CLK", "WE"), parts, nets);
        return new FlatCircuit(parts, nets);
    }

    /** {@code part} with an input pin «part-NAME» on each of its first pins (the memory's CS stays unconnected). */
    private static void addWithInputs(FlatComponent part, List<String> inputs, List<FlatComponent> parts,
                                      List<FlatNet> nets) {
        parts.add(part);
        for (int pin = 0; pin < inputs.size(); pin++) {
            String id = part.id() + "-" + inputs.get(pin);
            int width = part.type().pin(pin).width();
            if (!inputs.get(pin).equals("CS")) {
                parts.add(part(id, InterfacePins.INPUT_PIN, Map.of("value", "0", InterfacePins.WIDTH, width)));
                nets.add(new FlatNet("net-" + id, List.of(new FlatPinRef(id, 0), new FlatPinRef(part.id(), pin)),
                        width, false));
            }
        }
    }

    /** A byte written to both every so often, so what they show differs all along the history. */
    private void livedWithScreens() {
        thread.setHistory(true, new HistoryLimits(LIMIT, EVENTS_PER_PHOTO));
        paused(circuitWithScreens());
        thread.setInputs(Map.of("ram-WE", Value.ONE, "tty-WE", Value.ONE));
        for (int letter = 0; letter < 8; letter++) {
            thread.setInputs(Map.of("ram-D", Value.of(8, 'a' + letter), "tty-D", Value.of(8, 'a' + letter)));
            thread.stepWithin(LIVED / 16, BUDGET);
            thread.setInputs(Map.of("ram-CLK", Value.ONE, "tty-CLK", Value.ONE));
            thread.stepWithin(LIVED / 16, BUDGET);
            thread.setInputs(Map.of("ram-CLK", Value.ZERO, "tty-CLK", Value.ZERO));
        }
        ticks(20);
    }

    /** Everything published for the windows. */
    private record Shown(SimulationSnapshot snapshot, WaveformSnapshot waveforms, HistorySummary history,
                         Optional<MemoryMapFrame> memory, Optional<TerminalWindowFrame> terminal,
                         OptionalLong nextEventTime, Optional<PauseNotice> pause) {
    }

    private Shown shown() {
        return new Shown(thread.latestSnapshot(), thread.latestWaveforms(), thread.latestHistory(),
                thread.latestMemoryMap(), thread.latestTerminalFrame("tty"), thread.latestNextEventTime(),
                thread.latestPauseNotice());
    }

    private static MemoryMapRequest wholeMemory() {
        return new MemoryMapRequest("ram", 0, 1, 16);
    }

    private static TerminalRequest wholeTerminal() {
        return new TerminalRequest("tty", 0, 0);
    }

    @Test
    void nothingOfThePastIsPublishedWhileItLooksBack() {
        livedWithScreens();
        thread.setMemoryMapRequest(Optional.of(wholeMemory()));
        thread.setTerminalRequest(wholeTerminal());
        ticks(20);
        Shown before = shown();
        Optional<StepReport> step = thread.latestStep();
        assertThat(before.memory()).isPresent();
        assertThat(before.terminal()).isPresent();
        CompletableFuture<Optional<MemoryContents>> words = thread.requestMemoryContents("ram");
        thread.tick();

        thread.searchNetChange(PREVIOUS);
        thread.tick();
        Shown during = shown();
        assertThat(during.snapshot().running()).isTrue();
        assertThat(during.snapshot().withRunning(false)).isEqualTo(before.snapshot());
        assertThat(during.waveforms().time()).isEqualTo(before.waveforms().time());
        assertThat(during.waveforms().traces()).isEqualTo(before.waveforms().traces());
        assertThat(during.history()).isEqualTo(before.history());
        assertThat(during.memory()).isEqualTo(before.memory());
        assertThat(during.terminal()).isEqualTo(before.terminal());
        int slices = 0;
        while (thread.netChangeProgress().isPresent()) {
            assertThat(shown()).isEqualTo(during);
            slices++;
            if (slices == 3) {
                assertReadingsAreOfTheStart(before, words.join());
            }
            thread.tick();
        }

        assertThat(slices).isGreaterThan(10);
        assertNothingGoesOn();
        assertThat(report().outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(withoutTheScreen(thread.latestSnapshot())).isEqualTo(withoutTheScreen(before.snapshot()));
        assertThat(thread.latestTerminalFrame("tty").orElseThrow().transcript())
                .isEqualTo(before.terminal().orElseThrow().transcript());
        assertThat(thread.latestHistory()).isEqualTo(before.history());
        assertThat(thread.latestWaveforms().traces()).isEqualTo(before.waveforms().traces());
        assertThat(thread.latestStep()).as("no new step: it did not move").isEqualTo(step);
    }

    /** A Terminal put back where it was has the same screen with a new version, as after any ◀. */
    private static SimulationSnapshot withoutTheScreen(SimulationSnapshot snapshot) {
        Map<String, VisibleState> states = new HashMap<>(snapshot.componentStates());
        states.remove("tty");
        return new SimulationSnapshot(snapshot.revision(), snapshot.token(), snapshot.time(), snapshot.running(),
                snapshot.netValues(), states, snapshot.problems(), snapshot.failure());
    }

    private void assertReadingsAreOfTheStart(Shown before, Optional<MemoryContents> words) {
        CompletableFuture<RequestReport> report = thread.report();
        CompletableFuture<HistorySummary> history = thread.requestHistorySummary();
        CompletableFuture<Optional<MemoryContents>> memory = thread.requestMemoryContents("ram");
        CompletableFuture<Optional<TerminalReading>> terminal = thread.requestTerminalReading("tty", 0, 100);
        CompletableFuture<SimulationSnapshot> published = thread.published();
        CompletableFuture<RequestReport> refused = thread.stepWithin(5, BUDGET);
        thread.tick();
        assertThat(thread.netChangeProgress()).as("reading does not stop it").isPresent();
        assertThat(report.join().snapshot()).isEqualTo(before.snapshot().withRunning(true));
        assertThat(report.join().nextEventTime()).isEqualTo(before.nextEventTime());
        assertThat(history.join()).isEqualTo(before.history());
        assertThat(memory.join()).isEqualTo(words);
        assertThat(terminal.join().orElseThrow().time()).isEqualTo(before.snapshot().time());
        assertThat(published).as("it waits for the search").isNotDone();
        assertThat(refused.join().status()).isEqualTo(RequestReport.Status.REFUSED_WHILE_RUNNING);
        assertThat(refused.join().snapshot()).isEqualTo(report.join().snapshot());
    }

    @Test
    void aWindowOpenedWhileItLooksBackShowsWhereTheSimulationStands() {
        livedWithScreens();
        thread.setMemoryMapRequest(Optional.of(wholeMemory()));
        thread.setTerminalRequest(wholeTerminal());
        ticks(20);
        Shown expected = shown();
        thread.setMemoryMapRequest(Optional.empty());
        thread.removeTerminalRequest("tty");
        ticks(20);
        thread.searchNetChange(PREVIOUS);
        ticks(4);

        thread.setMemoryMapRequest(Optional.of(wholeMemory()));
        thread.setTerminalRequest(wholeTerminal());
        thread.tick();

        assertThat(thread.netChangeProgress()).isPresent();
        assertThat(thread.latestMemoryMap().orElseThrow().time()).isEqualTo(expected.snapshot().time());
        assertThat(thread.latestMemoryMap().orElseThrow().cells())
                .isEqualTo(expected.memory().orElseThrow().cells());
        assertThat(thread.latestTerminalFrame("tty").orElseThrow().transcript())
                .isEqualTo(expected.terminal().orElseThrow().transcript()).contains("abcdefgh");
    }

    @Test
    void aClickWhileItLooksBackFindsTheSimulationWhereItWas() {
        lookingBack();

        thread.interact("s");
        thread.tick();

        assertNothingGoesOn();
        assertThat(report().outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(report().time()).isEqualTo(LIVED);
        assertThat(thread.latestSnapshot().time()).isEqualTo(LIVED);
        assertThat(thread.latestSnapshot().netValues()).containsEntry("d", Value.ONE);
        assertThat(thread.latestHistoryNotice()).as("no future was lost").isEmpty();
    }

    @Test
    void anEditWhileItLooksBackAppliesWhereTheSimulationWas() {
        lookingBack();

        thread.update(new FlatCircuit(List.of(switchAtZero("s")), List.of(net("d", new FlatPinRef("s", 0)))));
        thread.tick();

        assertNothingGoesOn();
        assertThat(thread.latestSnapshot().time()).isEqualTo(LIVED);
        assertThat(thread.latestSnapshot().failure()).isEmpty();
        assertThat(thread.latestSnapshot().netValues()).doesNotContainKey("n");
    }

    /** A click on switch s as the document does it, its «Valor» with it. */
    private void turnTheSwitch(String value) {
        thread.takeLiveValues(Map.of("s", Map.of(StandardComponentTypes.VALUE, value)));
    }

    @Test
    void backwardTheSwitchesAreGivenBackAndTheStepGoesBackInTime() {
        pausedWithHistory(circuit(), 100);
        turnTheSwitch("1");
        thread.stepWithin(100, BUDGET);
        turnTheSwitch("0");
        thread.stepWithin(LIVED, BUDGET);
        ticks(2);
        List<Map<String, Map<String, Object>>> told = new ArrayList<>();
        thread.setRewoundLiveValuesListener(told::add);

        thread.searchNetChange(PREVIOUS);
        tickUntilItEnds();
        assertThat(report().time()).isEqualTo(200);
        assertThat(told).as("it is 0 again, as at the start").isEmpty();
        thread.searchNetChange(PREVIOUS);
        tickUntilItEnds();

        assertThat(report().outcome()).isEqualTo(Outcome.FOUND);
        assertThat(report().before()).isEqualTo(Value.ZERO);
        assertThat(report().after()).isEqualTo(Value.ONE);
        assertThat(told).hasSize(1);
        assertThat(told.getFirst().get("s")).containsEntry(StandardComponentTypes.VALUE, "1");
        assertThat(thread.latestStep().orElseThrow().result().fromTime()).isEqualTo(200);
        assertThat(thread.latestStep().orElseThrow().result().time()).isEqualTo(100);
        assertThat(thread.latestHistory().hasFuture()).isTrue();
        assertThat(thread.latestWaveforms().time()).isEqualTo(100);

        told.clear();
        thread.searchNetChange(NEXT); // the click of the saved future is told too
        tickUntilItEnds();
        assertThat(report().time()).isEqualTo(200);
        assertThat(told).hasSize(1);
        assertThat(told.getFirst().get("s")).containsEntry(StandardComponentTypes.VALUE, "0");
    }

    @Test
    void aPauseOfThePastIsNotAskedAgain() {
        paused(new FlatCircuit(List.of(ScriptedSource.of("x", Value.ZERO, List.of(5L), new Drive(9, Value.ZERO)),
                clockAndSwitches().getFirst(), switchAtZero("s")),
                List.of(net("x", new FlatPinRef("x", 0)), net("n", new FlatPinRef("k", 0)),
                        net("d", new FlatPinRef("s", 0)))));
        thread.setHistory(true, new HistoryLimits(LIMIT, 1)); // a photo at every instant, the pause in one of them
        thread.stepWithin(100, BUDGET);
        ticks(2);
        long notice = thread.latestPauseNotice().orElseThrow().sequence();
        long time = thread.latestPauseNotice().orElseThrow().time();
        AtomicBoolean heldByAPhoto = new AtomicBoolean();

        thread.searchNetChange(PREVIOUS);
        thread.tick();
        while (thread.netChangeProgress().isPresent()) {
            thread.tick();
            heldByAPhoto.compareAndSet(false, engine.pendingPause().isPresent());
        }

        assertThat(heldByAPhoto).as("a photo was taken with the pause waiting").isTrue();
        assertThat(report().outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(thread.latestPauseNotice().orElseThrow().sequence()).isEqualTo(notice);
        assertThat(thread.latestPauseNotice().orElseThrow().time()).isEqualTo(time);
        assertThat(thread.latestSnapshot().time()).isEqualTo(100);
    }

    // ---- asking again, and every way of ending

    @Test
    void fiftyRequestsInARowAreOneSearch() {
        pausedWithHistory(circuit(), LIVED);

        for (int repeat = 0; repeat < 50; repeat++) {
            thread.searchNetChange(PREVIOUS);
        }
        assertThat(thread.pendingRequests()).isEqualTo(1);
        thread.tick();
        for (int repeat = 0; repeat < 50; repeat++) {
            thread.searchNetChange(PREVIOUS);
            thread.tick();
        }
        tickUntilItEnds();

        assertThat(report().sequence()).as("the ones asked while it went on were ignored").isEqualTo(1);
        assertThat(thread.pendingRequests()).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void stoppingOrPausingEndsItPausedWithNothingLeft(boolean backward) {
        for (Runnable stop : List.<Runnable>of(() -> thread.stopNetChangeSearch(backward ? PREVIOUS : NEXT),
                thread::pause)) {
            if (backward) {
                lookingBack();
            } else {
                lookingForward();
            }
            stop.run();
            thread.tick();

            assertNothingGoesOn();
            assertThat(report().outcome()).isEqualTo(Outcome.STOPPED);
            assertThat(report().time()).isEqualTo(engine.now());
            thread.setHistory(false, HistoryLimits.of(LIMIT));
            thread.restart(circuit(), Map.of());
        }
    }

    @Test
    void stoppingAnEqualSearchOfAnotherWindowLeavesThisOneGoingOn() {
        lookingForward();

        thread.stopNetChangeSearch(new NetChangeRequest(NEXT.netId(), NEXT.label(), NEXT.backward()));
        thread.tick();

        assertThat(thread.netChangeProgress()).isPresent();
    }

    @Test
    void aSearchAskedAgainBeforeItStartsIsStoppedByWhoAskedLast() {
        paused(circuit());
        NetChangeRequest again = new NetChangeRequest(NEXT.netId(), NEXT.label(), NEXT.backward());
        thread.searchNetChange(NEXT);
        thread.searchNetChange(again);
        thread.stopNetChangeSearch(NEXT);
        ticks(2);
        assertThat(thread.netChangeProgress()).isPresent();

        thread.stopNetChangeSearch(again);
        thread.tick();

        assertNothingGoesOn();
        assertThat(report().outcome()).isEqualTo(Outcome.STOPPED);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void restartingForgetsIt(boolean backward) {
        if (backward) {
            lookingBack();
        } else {
            lookingForward();
        }

        thread.restart(circuit(), Map.of("n", "n"));
        thread.tick();

        assertNothingGoesOn();
        assertThat(thread.latestSnapshot().time()).isZero();
        assertThat(thread.latestNetChange()).as("of a timeline that is gone").isEmpty();
        assertThat(thread.latestStep()).isEmpty();
    }

    @Test
    void switchingTheHistoryOffEndsItWhereTheSimulationWas() {
        lookingBack();

        thread.setHistory(false, HistoryLimits.of(LIMIT));
        thread.tick();

        assertNothingGoesOn();
        assertThat(thread.latestSnapshot().time()).isEqualTo(LIVED);
        assertThat(thread.latestHistory().enabled()).isFalse();
        thread.searchNetChange(PREVIOUS);
        tickUntilItEnds();
        assertThat(report().sequence()).as("with the history off nothing starts").isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void closingLeavesNothingGoingOn(boolean backward) {
        if (backward) {
            lookingBack();
        } else {
            lookingForward();
        }
        long shownTime = thread.latestSnapshot().time();

        thread.close();

        assertThat(thread.netChangeProgress()).isEmpty();
        assertThat(engine.now()).isEqualTo(shownTime);
    }

    @Test
    void anotherStepOrTravelEndsItAndThenRuns() {
        lookingBack();
        thread.advanceToNextEvent();
        thread.tick();
        assertNothingGoesOn();
        assertThat(thread.latestSnapshot().time()).isEqualTo(LIVED + 1);

        thread.searchNetChange(PREVIOUS);
        ticks(3);
        thread.rewind(RewindKind.EVENT);
        thread.tick();
        assertNothingGoesOn();
        assertThat(thread.latestSnapshot().time()).isEqualTo(LIVED);

        thread.searchNetChange(NEXT);
        ticks(2);
        thread.goToTime(30);
        thread.tick();
        assertNothingGoesOn();
        assertThat(thread.latestSnapshot().time()).isEqualTo(30);
    }

    @Test
    void startingEndsItAndRuns() {
        lookingBack();

        thread.resume();
        thread.tick();

        assertThat(thread.netChangeProgress()).isEmpty();
        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(thread.latestSnapshot().time()).isGreaterThanOrEqualTo(LIVED);
        NetChangeReport before = report();
        thread.searchNetChange(NEXT);
        ticks(3);
        assertThat(thread.netChangeProgress()).as("ignored while running").isEmpty();
        assertThat(report()).isEqualTo(before);
        assertThat(thread.latestSnapshot().running()).isTrue();
    }

    @Test
    void aPlaybackStopsWhereItIsBeforeLookingBack() {
        pausedWithHistory(circuit(), LIVED);
        thread.setSpeed(1);
        thread.playBackward();
        ticks(10);
        assertThat(thread.playingBackward()).isTrue();

        thread.searchNetChange(PREVIOUS);
        ticks(3);

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.netChangeProgress()).isPresent();
        long stands = thread.latestSnapshot().time();
        assertThat(stands).isLessThan(LIVED);
        thread.playBackward(); // and the other way round: the search goes back to where it began first
        thread.tick();
        assertThat(thread.netChangeProgress()).isEmpty();
        assertThat(thread.playingBackward()).isTrue();
        assertThat(thread.latestSnapshot().time()).isLessThanOrEqualTo(stands).isGreaterThan(stands - 100);
    }

    /** At t = 5 an output wired to its own input starts inverting itself with no delay, forever. */
    private static FlatCircuit ringing() {
        ComponentType ringing = new ComponentType("test-ringing", ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("in", 0, 1), PinSpec.output("out", 2, 1)), List.of(),
                parameters -> new Behavior() {
                    @Override
                    public void initialize(BehaviorContext context) {
                        context.schedule(5, () -> context.drive(1, Value.ONE, 0));
                    }

                    @Override
                    public void inputChanged(BehaviorContext context, int pinIndex) {
                        context.drive(1, context.input(0).not(), 0);
                    }
                });
        return new FlatCircuit(List.of(new FlatComponent("x", ringing, Map.of()), clockAndSwitches().getFirst(),
                switchAtZero("s")), List.of(net("loop", new FlatPinRef("x", 0), new FlatPinRef("x", 1)),
                net("n", new FlatPinRef("k", 0)), net("d", new FlatPinRef("s", 0))));
    }

    @Test
    void aZeroDelayLoopEndsItWithItsNotice() {
        paused(ringing());

        thread.searchNetChange(NEXT);
        ticks(4);

        assertNothingGoesOn();
        assertThat(thread.latestPauseNotice().orElseThrow().messageKey())
                .isEqualTo(SimulationLimitException.TOO_MANY_EVENTS);
        assertThat(thread.latestNetChange()).as("the notice says it").isEmpty();
        assertThat(thread.latestStep().orElseThrow().result().fromTime()).isZero();
    }

    @Test
    void aFailureWhileItLooksBackLeavesTheSimulationWhereItWas() {
        AtomicBoolean broken = new AtomicBoolean();
        pausedWithHistory(new FlatCircuit(List.of(EngineGoToTimeTest.breakable(broken), switchAtZero("s")),
                List.of(net("d", new FlatPinRef("s", 0)))), LIVED);
        thread.searchNetChange(PREVIOUS);
        thread.tick();
        assertThat(thread.netChangeProgress()).isPresent();

        broken.set(true);
        thread.tick();

        assertNothingGoesOn();
        assertThat(thread.latestSnapshot().failure()).isPresent();
        assertThat(thread.latestSnapshot().time()).isEqualTo(LIVED);
        assertThat(thread.latestNetChange()).isEmpty();
    }

    @Test
    void whoWaitsForWhatWasAskedWaitsForTheEndOfTheSearch() {
        pausedWithHistory(circuit(), 50);
        thread.searchNetChange(PREVIOUS);
        CompletableFuture<SimulationSnapshot> published = thread.published();
        ticks(2);
        assertThat(published).isNotDone();

        tickUntilItEnds();

        assertThat(published.join().running()).isFalse();
        assertThat(published.join().time()).isEqualTo(50);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void whoAskedBeforeTheSearchDoesNotWaitForIt(boolean backward) {
        pausedWithHistory(circuit(), LIVED);

        thread.interact("r");
        CompletableFuture<SimulationSnapshot> published = thread.published();
        thread.searchNetChange(backward ? PREVIOUS : NEXT);
        thread.tick();

        assertThat(thread.netChangeProgress()).isPresent();
        assertThat(published).isCompleted();
        assertThat(published.join().time()).isEqualTo(LIVED);
        assertThat(published.join().netValues()).containsEntry("r", Value.ONE);
        assertThat(published.join().running()).isFalse();
    }

    // ---- with a budget (the AI)

    private NetChangeRun searched(NetChangeRequest request, int count, long budget) {
        CompletableFuture<NetChangeRun> run = thread.searchNetChangeWithin(request, count, budget);
        thread.tick();
        assertThat(run).isCompleted();
        return run.join();
    }

    @Test
    void theAiRepeatsItUpToTheFirstThatFindsNothing() {
        thread.setHistory(true, new HistoryLimits(LIMIT, EVENTS_PER_PHOTO));
        paused(new FlatCircuit(List.of(ScriptedSource.of("x", Value.ZERO, List.of(), new Drive(7, Value.ONE),
                new Drive(9, Value.ZERO))), List.of(net("d", new FlatPinRef("x", 0)))));

        NetChangeRun forward = searched(NEXT, 3, BUDGET);

        assertThat(forward.found()).isEqualTo(2);
        assertThat(forward.last().orElseThrow().outcome()).isEqualTo(Outcome.STABLE);
        assertThat(forward.report().status()).isEqualTo(RequestReport.Status.COMPLETED);
        assertThat(forward.report().snapshot().time()).isEqualTo(9);
        assertThat(forward.report().eventsProcessed()).isPositive();
        assertThat(thread.latestStep().orElseThrow().result().fromTime()).isZero();
        assertThat(thread.latestStep().orElseThrow().result().changedNets()).contains("d");

        NetChangeRun backward = searched(PREVIOUS, 3, BUDGET);
        assertThat(backward.found()).isEqualTo(1);
        assertThat(backward.last().orElseThrow().outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(backward.report().snapshot().time()).isEqualTo(7);
        assertThat(backward.report().eventsProcessed()).isZero();
        long step = thread.latestStep().orElseThrow().sequence();
        NetChangeRun nothing = searched(PREVIOUS, 1, BUDGET);
        assertThat(nothing.found()).isZero();
        assertThat(thread.latestStep().orElseThrow().sequence()).as("it did not move").isEqualTo(step);
        assertNothingGoesOn();
    }

    @Test
    void aBudgetThatRunsOutEndsItWhereItGot() {
        paused(circuit());

        NetChangeRun run = searched(NEXT, 1, 100);

        assertThat(run.report().status()).isEqualTo(RequestReport.Status.BUDGET_EXCEEDED);
        assertThat(run.found()).isZero();
        assertThat(run.last().orElseThrow().outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(run.last().orElseThrow().time()).isEqualTo(run.report().snapshot().time()).isPositive();
        assertNothingGoesOn();
    }

    @Test
    void theAiIsRefusedWhileRunningOrLookingAndGetsNothingWithTheHistoryOff() {
        paused(circuit());
        assertThat(searched(PREVIOUS, 1, BUDGET).last()).as("the history is off").isEmpty();

        thread.searchNetChange(NEXT);
        thread.tick();
        NetChangeRun looking = searched(NEXT, 1, BUDGET);
        assertThat(looking.report().status()).isEqualTo(RequestReport.Status.REFUSED_WHILE_RUNNING);
        assertThat(looking.last()).isEmpty();
        assertThat(thread.netChangeProgress()).as("the user's goes on").isPresent();

        thread.resume();
        NetChangeRun running = searched(NEXT, 1, BUDGET);
        assertThat(running.report().status()).isEqualTo(RequestReport.Status.REFUSED_WHILE_RUNNING);
        assertThat(thread.latestSnapshot().running()).isTrue();
    }
}
