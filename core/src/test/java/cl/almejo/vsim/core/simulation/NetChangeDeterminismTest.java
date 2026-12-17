package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The changes of a net found going forward over a run are the ones found coming back, in reverse, and at each of them
 * the whole engine is as a straight run without history had it (spec 2026-12-16-hasta-que-cambie-un-cable-design §6.1):
 * every bundled example, with random inputs and photo intervals, its waveforms checked against the recorded ones.
 */
class NetChangeDeterminismTest {

    private static final int SEEDS = 3;
    private static final int OPERATIONS = 25;
    private static final int MAXIMUM_ADVANCE = 400;
    private static final int NETS = 3;
    /** Changes looked at per net: the busiest nets change at every instant. */
    private static final int MAXIMUM_CHANGES = 60;
    private static final long LIMIT = 256L * 1024 * 1024;
    private static final int[] EVENTS_PER_PHOTO = {1, 7, 60, 500};

    static Stream<String> examples() {
        return BundledCircuits.builders().keySet().stream();
    }

    /** A change found and the whole engine right after it. */
    private record Change(Value before, Value after, EngineState state) {
    }

    @ParameterizedTest
    @MethodSource("examples")
    void forwardAndBackwardFindTheSameChangesAndEachIsAsInTheStraightRun(String example) {
        for (int seed = 0; seed < SEEDS; seed++) {
            new Run(example, new Random(example.hashCode() * 31L + seed)).check();
        }
    }

    private static final class Run {

        private final String example;
        private final Random random;
        private final SimulationEngine engine;
        private final SimulationEngine straight;
        private final NetChangeSearch search;
        /** The states of the straight run at the end of every time and after every input, by position and inputs. */
        private final Map<String, List<EngineState>> states = new HashMap<>();
        private long inputs;

        Run(String example, Random random) {
            this.example = example;
            this.random = random;
            engine = started();
            straight = started();
            search = new NetChangeSearch(engine);
            engine.checkWaveformReplay(true);
            List<String> nets = nets();
            Map<String, String> probes = new HashMap<>();
            nets.forEach(net -> probes.put(net, net));
            engine.setProbes(probes);
            engine.setEventsPerPhoto(EVENTS_PER_PHOTO[random.nextInt(EVENTS_PER_PHOTO.length)]);
            engine.setHistoryEnabled(true, LIMIT);
        }

        private SimulationEngine started() {
            return new ExampleSimulation(BundledCircuits.builders().get(example).get(), Map.of()).engine();
        }

        private List<String> nets() {
            List<String> all = new ArrayList<>(engine.snapshot().netValues().keySet().stream().sorted().toList());
            Collections.shuffle(all, random);
            return all.subList(0, Math.min(NETS, all.size()));
        }

        void check() {
            keep();
            for (int operation = 0; operation < OPERATIONS; operation++) {
                liveOn();
            }
            long end = engine.now();
            for (String net : nets()) {
                engine.goToTime(end);
                engine.runUntil(end); // a search that repeated the last event ended there, before the quiet time after
                assertThat(StateDifference.between(straight.saveState(), engine.saveState())).isEqualTo("none");
                List<Change> backward = changes(net, true);
                boolean all = backward.size() < MAXIMUM_CHANGES;
                if (all) {
                    engine.rewind(RewindKind.EVENT, Integer.MAX_VALUE); // also before the inputs given at t = 0
                }
                // after going as far back as it looked, the changes after that one are found again going forward
                List<Change> again = new ArrayList<>();
                int missing = all ? backward.size() : backward.size() - 1;
                for (int change = 0; change < missing; change++) {
                    again.add(look(net, false));
                }
                assertSameInReverse(net, again, backward);
            }
        }

        private void assertSameInReverse(String net, List<Change> forward, List<Change> backward) {
            for (int index = 0; index < forward.size(); index++) {
                Change there = forward.get(forward.size() - 1 - index);
                Change back = backward.get(index);
                String where = "%s, net %s, change %d from the end".formatted(example, net, index);
                assertThat(there.before()).as(where).isEqualTo(back.before());
                assertThat(there.after()).as(where).isEqualTo(back.after());
                assertThat(StateDifference.between(there.state(), back.state())).as(where).isEqualTo("none");
            }
        }

        private List<Change> changes(String net, boolean backward) {
            List<Change> changes = new ArrayList<>();
            while (changes.size() < MAXIMUM_CHANGES) {
                Change change = look(net, backward);
                if (change == null) {
                    break;
                }
                changes.add(change);
            }
            return changes;
        }

        /** The next or the previous change; null when there is none. */
        private Change look(String net, boolean backward) {
            assertThat(search.start(new NetChangeRequest(net, net, backward))).isTrue();
            while (!search.advance(random::nextBoolean)) {
                engine.takePauseRequest();
            }
            NetChangeReport report = search.latestReport().orElseThrow();
            if (report.outcome() == Outcome.PAUSED) {
                engine.takePauseRequest();
                return look(net, backward);
            }
            engine.takePauseRequest();
            if (report.outcome() != Outcome.FOUND) {
                return null;
            }
            EngineState state = engine.saveState();
            List<String> differences = states.getOrDefault(key(engine, engine.historyInputsApplied()), List.of())
                    .stream().map(known -> StateDifference.between(known, state)).toList();
            assertThat(differences).as("%s, net %s at %d, as the straight run", example, net, engine.now())
                    .contains("none");
            return new Change(report.before(), report.after(), state);
        }

        /** The same on both engines: some time, or an input. */
        private void liveOn() {
            List<SimulationInput> candidates = inputs();
            if (random.nextInt(3) == 0 && !candidates.isEmpty()) {
                SimulationInput input = candidates.get(random.nextInt(candidates.size()));
                engine.apply(input);
                straight.apply(input);
                inputs++;
            } else {
                long until = engine.now() + 1 + random.nextInt(MAXIMUM_ADVANCE);
                engine.runUntil(until);
                while (straight.nextEventTime().orElse(Long.MAX_VALUE) <= until) {
                    straight.advanceToNextEvent();
                    keep();
                }
                straight.runUntil(until);
            }
            engine.takePauseRequest();
            keep();
        }

        private void keep() {
            straight.takePauseRequest();
            states.computeIfAbsent(key(straight, inputs), position -> new ArrayList<>()).add(straight.saveState());
        }

        private static String key(SimulationEngine engine, long inputs) {
            return engine.eventsRun() + "/" + engine.now() + "/" + inputs;
        }

        private List<SimulationInput> inputs() {
            List<SimulationInput> found = new ArrayList<>();
            engine.snapshot().componentStates().entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> addInputsOf(entry.getKey(), entry.getValue(), found));
            return found;
        }

        private void addInputsOf(String id, VisibleState state, List<SimulationInput> found) {
            if (state instanceof VisibleState.SwitchState switched) {
                found.add(switched.value().width() > 1
                        ? new SimulationInput.InteractBit(id, random.nextInt(switched.value().width()))
                        : new SimulationInput.Interact(id));
            }
            if (engine.typingQueueSize(id).isPresent()) {
                found.add(new SimulationInput.TypeBytes(id, new byte[]{(byte) ('a' + random.nextInt(26))}));
            }
        }
    }
}
