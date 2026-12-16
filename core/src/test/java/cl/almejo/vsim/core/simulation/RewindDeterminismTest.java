package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The determinism property of «volver atrás» (spec 2026-12-14-volver-atras-design §8.1): every bundled example runs a
 * random script of forward steps, user inputs (some in the middle of a time, as the AI's event budgets leave it) and
 * rewinds on an engine with the history on, and every state it reaches — after a rewind, going forward again over the
 * saved future, or past it after an input discarded the future — equals the state a straight run without history had
 * at the same position. The waveforms are checked too: re-simulated values must equal the recorded ones.
 */
class RewindDeterminismTest {

    private static final int SEEDS = 4;
    private static final int OPERATIONS = 60;
    private static final long LIMIT = 256L * 1024 * 1024;
    private static final int SMALL_LIMIT_PHOTOS = 4;
    private static final int[] EVENTS_PER_PHOTO = {7, 60, 500};
    private static final int MAXIMUM_ADVANCE = 1_500;
    private static final int MAXIMUM_BUDGET = 25;
    private static final int PROBES = 6;
    private static final int TRAVELS = 200;

    static Stream<String> examples() {
        return BundledCircuits.builders().keySet().stream();
    }

    @ParameterizedTest
    @MethodSource("examples")
    void everyStateAfterRewindingAndReplayingEqualsTheStraightRun(String example) {
        for (int seed = 0; seed < SEEDS; seed++) {
            new Script(example, new Random(example.hashCode() * 31L + seed)).run();
        }
    }

    /**
     * Going to a time of the saved history («arrastrar las ondas»): from anywhere, backward and forward, in any order,
     * the engine ends in the state the straight run had there.
     */
    @ParameterizedTest
    @MethodSource("examples")
    void everyTimeGoneToHasTheStateOfTheStraightRun(String example) {
        new Script(example, new Random(example.hashCode())).travel(TRAVELS);
    }

    /** One step of the run the history-on engine actually lives through (its future after discards). */
    private sealed interface Step {
    }

    private record Input(SimulationInput input) implements Step {
    }

    /** Ran on to {@code eventsRun} events, then let the time move to {@code time}. */
    private record RunTo(long eventsRun, long time) implements Step {
    }

    /**
     * A point of the run: the position and how many inputs were applied by then (an input stopped short by an event
     * budget, or one that runs no event, leaves the position as it was).
     */
    private record Point(Position position, long inputs) {
    }

    /** An engine without history that follows a timeline and keeps its state at every quiet point and step end. */
    private static final class StraightRun {

        private final SimulationEngine engine;
        private final Map<Point, List<EngineState>> states = new HashMap<>();
        private long inputs;

        StraightRun(String example) {
            engine = new ExampleSimulation(BundledCircuits.builders().get(example).get(), Map.of()).engine();
            keep();
        }

        static StraightRun following(String example, List<Step> timeline) {
            StraightRun run = new StraightRun(example);
            timeline.forEach(run::follow);
            return run;
        }

        void follow(Step step) {
            switch (step) {
                case Input input -> {
                    engine.apply(input.input());
                    inputs++;
                }
                case RunTo runTo -> runTo(runTo);
            }
            engine.takePauseRequest();
            keep();
        }

        private void runTo(RunTo target) {
            while (engine.eventsRun() < target.eventsRun()) {
                assertThat(engine.scheduler().runEvents(1)).as("the straight run has the event").isEqualTo(1);
                engine.takePauseRequest();
                if (engine.nextEventTime().isEmpty() || engine.nextEventTime().getAsLong() > engine.now()) {
                    keep();
                }
            }
            if (target.time() > engine.now()) {
                engine.runUntil(target.time());
                assertThat(engine.eventsRun()).as("no event before %d", target.time()).isEqualTo(target.eventsRun());
            } else if (target.time() < engine.now()) {
                // the history's engine went forward again over the saved future and passed the newest point reached
                // by events, stopping earlier in the quiet gap where the straight run had let the time move on
                engine.scheduler().moveTimeTo(target.time());
            }
        }

        /** The state once all that happened up to {@code time} had: the last one known by then, at that time. */
        EngineState stateAt(long time) {
            Point last = states.keySet().stream().filter(point -> point.position().time() <= time)
                    .max(Comparator.comparing(Point::position).thenComparing(Point::inputs)).orElseThrow();
            EngineState here = engine.saveState();
            engine.restoreState(states.get(last).getLast());
            engine.scheduler().moveTimeTo(time);
            EngineState there = engine.saveState();
            engine.restoreState(here);
            return there;
        }

        private void keep() {
            states.computeIfAbsent(new Point(new Position(engine.eventsRun(), engine.now()), inputs),
                    point -> new ArrayList<>()).add(engine.saveState());
        }
    }

    /** The random script on one example. */
    private static final class Script {

        private final String example;
        private final Random random;
        private final SimulationEngine engine;
        private final List<Step> timeline = new ArrayList<>();
        private StraightRun straight;

        Script(String example, Random random) {
            this.example = example;
            this.random = random;
            engine = new ExampleSimulation(BundledCircuits.builders().get(example).get(), Map.of()).engine();
            engine.setEventsPerPhoto(EVENTS_PER_PHOTO[random.nextInt(EVENTS_PER_PHOTO.length)]);
            engine.checkWaveformReplay(true);
            engine.setProbes(probes());
            // a third of the scripts keep only a few photos, so the oldest ones are dropped as the run goes on
            long limit = random.nextInt(3) == 0 ? engine.saveState().estimatedBytes() * SMALL_LIMIT_PHOTOS : LIMIT;
            engine.setHistoryEnabled(true, limit);
            straight = new StraightRun(example);
        }

        private Map<String, String> probes() {
            Map<String, String> probes = new HashMap<>();
            engine.snapshot().netValues().keySet().stream().sorted().limit(PROBES)
                    .forEach(net -> probes.put(net, net));
            return probes;
        }

        void run() {
            for (int operation = 0; operation < OPERATIONS; operation++) {
                int kind = random.nextInt(12);
                if (kind < 2) {
                    rewind();
                } else if (kind >= 10) {
                    goToSomeTime();
                } else if (kind < 4) {
                    input();
                } else {
                    forward(kind);
                }
            }
            while (hasFuture()) {
                forward(4);
            }
            assertSame(straight.engine.saveState(), example + " at the end");
        }

        /** A run forward with inputs, then {@code times} random times of it. */
        void travel(int times) {
            for (int operation = 0; operation < OPERATIONS; operation++) {
                if (random.nextInt(3) == 0) {
                    input();
                } else {
                    forward(4 + random.nextInt(6));
                }
            }
            for (int time = 0; time < times; time++) {
                goToSomeTime();
            }
            goTo(Long.MAX_VALUE);
            assertThat(hasFuture()).as("%s at the newest time", example).isFalse();
            assertThat(engine.waveforms().headTime()).as("%s at the newest time", example).isEqualTo(engine.now());
        }

        /** A random time, sometimes a little outside the saved ones. */
        private void goToSomeTime() {
            HistorySummary saved = engine.historySummary();
            long oldest = saved.oldest().orElseThrow().time();
            long newest = Math.max(oldest, saved.head().orElseThrow().time());
            goTo(oldest - 2 + random.nextLong(newest - oldest + 5));
        }

        private void goTo(long time) {
            HistorySummary saved = engine.historySummary();
            long expected = Math.min(Math.max(time, saved.oldest().orElseThrow().time()),
                    saved.head().orElseThrow().time());

            assertThat(engine.goToTime(time)).contains(new Position(engine.eventsRun(), engine.now()));

            assertThat(engine.now()).as(example).isEqualTo(expected);
            assertSame(straight.stateAt(expected), "%s at time %d".formatted(example, expected));
            if (!hasFuture()) {
                // after the last event and before the newest time: from here on the run lives from this time
                RunTo end = new RunTo(engine.eventsRun(), engine.now());
                timeline.add(end);
                straight.follow(end);
            }
        }

        private boolean hasFuture() {
            return engine.historySummary().hasFuture() || engine.historyInputsApplied() < engine.historyInputCount();
        }

        private void forward(int kind) {
            switch (kind) {
                case 4, 5 -> engine.advance(1 + random.nextInt(MAXIMUM_ADVANCE));
                case 6 -> engine.advanceToNextEvent();
                case 7 ->
                        engine.advanceToNextClockEdge(random.nextBoolean() ? ClockEdgeMode.ANY : ClockEdgeMode.FALLING);
                default -> engine.runWithEventBudget(1 + random.nextInt(MAXIMUM_BUDGET),
                        () -> engine.advance(MAXIMUM_ADVANCE));
            }
            afterGoingForward();
        }

        private void afterGoingForward() {
            engine.takePauseRequest();
            if (hasFuture()) {
                assertSameAsTheStraightRunIfItStoppedHere();
                return;
            }
            RunTo end = new RunTo(engine.eventsRun(), engine.now());
            timeline.add(end);
            straight.follow(end);
            assertSameAsStraight("going forward");
        }

        private void input() {
            List<SimulationInput> candidates = inputs();
            if (candidates.isEmpty()) {
                return;
            }
            if (hasFuture()) {
                // a budget may have stopped a replayed input halfway, a point the straight run never stops at:
                // finish the current time first (the input's own zero-delay events), as the user's input would
                engine.advance(0);
                afterGoingForward();
            }
            if (hasFuture()) {
                truncateTimelineAtTheCursor();
                straight = StraightRun.following(example, timeline);
            }
            SimulationInput input = candidates.get(random.nextInt(candidates.size()));
            engine.apply(input);
            engine.takePauseRequest();
            timeline.add(new Input(input));
            straight.follow(new Input(input));
            assertSameAsStraight("after " + input);
        }

        private void rewind() {
            RewindKind[] kinds = RewindKind.values();
            int count = 1 + random.nextInt(3);
            for (int rewinds = 0; rewinds < count; rewinds++) {
                Optional<RewindResult> rewind = engine.rewind(kinds[random.nextInt(kinds.length)]);
                if (rewind.isEmpty()) {
                    return;
                }
                assertThat(rewind.get().to()).isEqualTo(new Position(engine.eventsRun(), engine.now()));
                assertSameAsTheStraightRunHere();
            }
            if (random.nextInt(4) == 0) {
                changeTheLimitWhileRewound();
            }
        }

        /** Preferencias changes the limit while rewound (review I2): going forward must still replay the inputs. */
        private void changeTheLimitWhileRewound() {
            long smallest = engine.saveState().estimatedBytes();
            engine.setHistoryEnabled(true, random.nextBoolean() ? smallest : smallest * SMALL_LIMIT_PHOTOS);
        }

        private void assertSameAsStraight(String when) {
            assertSame(straight.engine.saveState(), "%s %s".formatted(example, when));
        }

        private void assertSame(EngineState expected, String when) {
            assertThat(StateDifference.between(expected, engine.saveState())).as(when).isEqualTo("none");
        }

        /** After a rewind the engine is where the straight run stopped once: its state must be one it had there. */
        private void assertSameAsTheStraightRunHere() {
            assertThat(straight.states).as("%s: a rewind lands where the straight run stopped", example)
                    .containsKey(point());
            assertSameAsTheStraightRunIfItStoppedHere();
        }

        /** Going forward over the saved future may stop anywhere; where the straight run stopped too, they agree. */
        private Point point() {
            return new Point(new Position(engine.eventsRun(), engine.now()), engine.historyInputsApplied());
        }

        private void assertSameAsTheStraightRunIfItStoppedHere() {
            Point point = point();
            List<EngineState> known = straight.states.get(point);
            if (known != null) {
                EngineState actual = engine.saveState();
                List<String> differences = known.stream().map(state -> StateDifference.between(state, actual)).toList();
                assertThat(differences).as("%s at %s", example, point).contains("none");
            }
        }

        /** Keeps the timeline up to where the engine is now, before the input that discards the rest. */
        private void truncateTimelineAtTheCursor() {
            long eventsRun = engine.eventsRun();
            long time = engine.now();
            long inputsApplied = engine.historyInputsApplied();
            List<Step> kept = new ArrayList<>();
            long inputs = 0;
            for (Step step : timeline) {
                if (step instanceof Input) {
                    if (inputs == inputsApplied) {
                        break;
                    }
                    inputs++;
                } else if (step instanceof RunTo runTo
                        && (runTo.eventsRun() > eventsRun || (runTo.eventsRun() == eventsRun && runTo.time() > time))) {
                    break;
                }
                kept.add(step);
            }
            kept.add(new RunTo(eventsRun, time));
            timeline.clear();
            timeline.addAll(kept);
        }

        /** What the user can do to this example now: click switches, type, restore memories, clear terminals. */
        private List<SimulationInput> inputs() {
            List<SimulationInput> inputs = new ArrayList<>();
            engine.snapshot().componentStates().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> addInputsFor(entry.getKey(), entry.getValue(), inputs));
            return inputs;
        }

        private void addInputsFor(String id, VisibleState state, List<SimulationInput> inputs) {
            if (state instanceof VisibleState.SwitchState switchState) {
                inputs.add(switchState.value().width() > 1
                        ? new SimulationInput.InteractBit(id, random.nextInt(switchState.value().width()))
                        : new SimulationInput.Interact(id));
            }
            if (engine.typingQueueSize(id).isPresent()) {
                inputs.add(new SimulationInput.TypeBytes(id, new byte[]{(byte) ('a' + random.nextInt(26))}));
            }
            if (engine.memory(id).isPresent()) {
                inputs.add(new SimulationInput.RestoreMemory(id));
            }
            if (engine.terminal(id).isPresent()) {
                inputs.add(new SimulationInput.ClearTerminal(id));
                inputs.add(new SimulationInput.RereadGlyphs(id));
            }
        }
    }
}
