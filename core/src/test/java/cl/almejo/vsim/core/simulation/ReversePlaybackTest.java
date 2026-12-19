package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.terminal.TerminalFrame;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The determinism property of «Play hacia atrás»: on every bundled example, with inputs in the middle, every instant a
 * playback shows — its pieces built in slices of any length, split by events, by bytes or by the states that fit — is
 * what a normal rewind to that instant shows, in the same order and none missing, and stopping there leaves the engine
 * in the state that rewind leaves it.
 */
class ReversePlaybackTest {

    private static final long LIMIT = 256L * 1024 * 1024;
    private static final int EVENTS = 900;
    private static final int[] EVENTS_PER_PHOTO = {40, 300, 100_000};
    private static final List<PlaybackBuilder.Limits> LIMITS = List.of(PlaybackBuilder.Limits.DEFAULT,
            new PlaybackBuilder.Limits(30, 1L << 20, 1L << 30), // many states fit: spread evenly
            new PlaybackBuilder.Limits(30, 1L << 20, 1), // none fits: one at a time, halving what is left
            new PlaybackBuilder.Limits(200, 1, 1L << 20)); // every frame is too heavy

    static Stream<String> examples() {
        return BundledCircuits.builders().keySet().stream();
    }

    /** One engine of {@code example} with history, run by a script with inputs; the same script each time. */
    private static SimulationEngine played(String example, int eventsPerPhoto) {
        SimulationEngine engine =
                new ExampleSimulation(BundledCircuits.builders().get(example).get(), Map.of()).engine();
        engine.setEventsPerPhoto(eventsPerPhoto);
        engine.setHistoryEnabled(true, LIMIT);
        Random random = new Random(example.hashCode());
        long begin = engine.eventsRun();
        for (int operation = 0; operation < 120 && engine.eventsRun() - begin < EVENTS; operation++) {
            if (random.nextInt(4) == 0) {
                input(engine, random);
            } else {
                engine.advance(1 + random.nextInt(300));
            }
            engine.takePauseRequest();
        }
        return engine;
    }

    private static void input(SimulationEngine engine, Random random) {
        List<String> inputs = engine.snapshot().componentStates().entrySet().stream()
                .filter(entry -> entry.getValue() instanceof VisibleState.SwitchState
                        || engine.typingQueueSize(entry.getKey()).isPresent())
                .map(Map.Entry::getKey).sorted().toList();
        if (inputs.isEmpty()) {
            return;
        }
        String id = inputs.get(random.nextInt(inputs.size()));
        engine.apply(engine.typingQueueSize(id).isPresent()
                ? new SimulationInput.TypeBytes(id, new byte[]{(byte) ('a' + random.nextInt(26))})
                : new SimulationInput.InteractBit(id, 0));
    }

    private static ReversePlayback playback(SimulationEngine engine, PlaybackBuilder.Limits limits) {
        return new ReversePlayback(engine, engine.engineHistory().orElseThrow(), engine.snapshot(),
                windows -> windows, limits);
    }

    /** One instant back, building while it waits, in slices {@code timeLeft} cuts. */
    private static boolean stepBack(ReversePlayback playback, BooleanSupplier timeLeft) {
        while (true) {
            switch (playback.stepBack()) {
                case DONE -> {
                    return true;
                }
                case AT_THE_OLDEST -> {
                    return false;
                }
                case WAITING -> playback.buildAhead(timeLeft);
            }
        }
    }

    private static void assertSameInstant(SimulationSnapshot shown, SimulationSnapshot expected, String where) {
        assertThat(shown.time()).as(where).isEqualTo(expected.time());
        assertThat(shown.netValues()).as(where).isEqualTo(expected.netValues());
        assertThat(drawn(shown)).as(where).isEqualTo(drawn(expected));
        assertThat(shown.problems()).as(where).isEqualTo(expected.problems());
    }

    /** The visible states as drawn: without the screens' and the keyboards' versions, which count restores too. */
    private static Map<String, Object> drawn(SimulationSnapshot snapshot) {
        return snapshot.componentStates().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> drawn(entry.getValue())));
    }

    private static Object drawn(VisibleState state) {
        return switch (state) {
            case VisibleState.TerminalState terminal -> text(terminal.frame());
            case VisibleState.UartState uart -> List.of(uart.registers(), uart.received(),
                    uart.screen().map(screen -> text(screen.frame())).orElse(List.of()));
            case VisibleState.KeyboardState keyboard -> List.of(keyboard.queue(), keyboard.size(), keyboard.cursor());
            case VisibleState.PixelScreenState screen -> List.of(screen.image(), screen.cursorColumn(),
                    screen.cursorRow(), screen.outOfRange(), screen.writes());
            default -> state;
        };
    }

    private static List<String> text(TerminalFrame frame) {
        List<String> rows = new ArrayList<>();
        for (int row = 0; row < frame.rows(); row++) {
            StringBuilder cells = new StringBuilder();
            for (int column = 0; column < frame.columns(); column++) {
                cells.append(frame.cell(row, column));
            }
            rows.add(cells.toString());
        }
        rows.add(frame.cursorRow() + ", " + frame.cursorColumn());
        return rows;
    }

    @ParameterizedTest
    @MethodSource("examples")
    void everyInstantShownIsWhatARewindThereShowsHoweverItWasBuilt(String example) {
        for (int eventsPerPhoto : EVENTS_PER_PHOTO) {
            SimulationEngine rewinding = played(example, eventsPerPhoto);
            List<SimulationSnapshot> rewound = new ArrayList<>();
            while (rewinding.rewind(RewindKind.EVENT).isPresent()) {
                rewound.add(rewinding.snapshot());
            }
            for (PlaybackBuilder.Limits limits : LIMITS) {
                Random slices = new Random(7);
                ReversePlayback playback = playback(played(example, eventsPerPhoto), limits);
                int shown = 0;
                while (stepBack(playback, () -> slices.nextInt(5) > 0)) {
                    String where = "%s, a photo every %d, %s, instant %d"
                            .formatted(example, eventsPerPhoto, limits, shown);
                    assertThat(shown).as(where).isLessThan(rewound.size());
                    assertSameInstant(playback.snapshot(), rewound.get(shown), where);
                    shown++;
                }
                assertThat(shown).as("%s, a photo every %d, %s", example, eventsPerPhoto, limits)
                        .isEqualTo(rewound.size());
            }
        }
    }

    @ParameterizedTest
    @MethodSource("examples")
    void stoppingAnywhereLeavesTheEngineWhereARewindThereLeavesIt(String example) {
        Random random = new Random(11);
        for (PlaybackBuilder.Limits limits : LIMITS) {
            SimulationEngine engine = played(example, 300);
            SimulationEngine rewinding = played(example, 300);
            ReversePlayback playback = playback(engine, limits);
            int instants = random.nextInt(60);
            for (int instant = 0; instant < instants && stepBack(playback, () -> random.nextInt(5) > 0); instant++) {
                rewinding.rewind(RewindKind.EVENT);
            }
            playback.buildAhead(() -> random.nextInt(20) > 0); // it stops halfway through a piece ahead

            playback.stop();

            assertSameStates(rewinding, engine, example + " where it stopped");
            engine.advance(500);
            rewinding.advance(500);
            assertSameStates(rewinding, engine, example + " going forward again");
            assertThat(engine.historySummary().hasFuture()).isEqualTo(rewinding.historySummary().hasFuture());
        }
    }

    @ParameterizedTest
    @MethodSource("examples")
    void readingTheEngineAtTheInstantShownAnswersItAndDisturbsNothing(String example) {
        SimulationEngine rewinding = played(example, 300);
        for (PlaybackBuilder.Limits limits : LIMITS) {
            Random slices = new Random(5);
            SimulationEngine engine = played(example, 300);
            EngineState before = engine.saveState();
            ReversePlayback read = playback(engine, limits);
            ReversePlayback unread = playback(played(example, 300), limits);
            boolean moved = true;
            for (int instant = 0; moved && instant < 80; instant++) {
                read.buildAhead(() -> slices.nextInt(5) > 0); // it is read in the middle of a piece ahead
                if (slices.nextInt(3) == 0) {
                    String where = "%s, %s, instant %d".formatted(example, limits, instant);
                    assertSameInstant(read.readAtInstantShown(engine::snapshot), read.snapshot(), where);
                }
                moved = stepBack(read, () -> slices.nextInt(5) > 0);
                assertThat(stepBack(unread, () -> true)).isEqualTo(moved);
                assertSameInstant(read.snapshot(), unread.snapshot(), example);
            }
            read.abandon();
            assertThat(StateDifference.between(before, engine.saveState())).isEqualTo("none");
            assertThat(engine.historySummary().head()).isEqualTo(rewinding.historySummary().head());
        }
    }

    /** States of two engines: what they hold cannot be compared by identity, so what they show and their queues are. */
    private static void assertSameStates(SimulationEngine expected, SimulationEngine actual, String where) {
        assertSameInstant(actual.snapshot(), expected.snapshot(), where);
        assertThat(actual.eventsRun()).as(where).isEqualTo(expected.eventsRun());
        assertThat(actual.nextEventTime()).as(where).isEqualTo(expected.nextEventTime());
        assertThat(actual.historyInputsApplied()).as(where).isEqualTo(expected.historyInputsApplied());
    }

    @Test
    void aFailureWhileBuildingPutsTheEngineBackWhereThePlaybackBegan() {
        SimulationEngine engine = played("counter-4-bits", 300);
        EngineState before = engine.saveState();
        boolean future = engine.historySummary().hasFuture();
        int[] frames = {0};
        ReversePlayback playback = new ReversePlayback(engine, engine.engineHistory().orElseThrow(),
                engine.snapshot(), previous -> {
            if (++frames[0] == 5) {
                throw new IllegalStateException("no frame");
            }
            return previous;
        }, PlaybackBuilder.Limits.DEFAULT);

        assertThatThrownBy(() -> playback.buildAhead(() -> true)).hasMessage("no frame");

        assertThat(StateDifference.between(before, engine.saveState())).isEqualTo("none");
        assertThat(engine.historySummary().hasFuture()).isEqualTo(future);
    }
}
