package cl.almejo.vsim.core.simulation.history;

import cl.almejo.vsim.core.bundled.BundledCircuits;
import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.simulation.SimulationInput;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The photos, deltas, input log and memory account of the history. */
class SimulationHistoryTest {

    private static final long LIMIT = 64L * 1024 * 1024;

    private final SimulationEngine engine =
            new ExampleSimulation(BundledCircuits.builders().get("counter-4-bits").get(), Map.of()).engine();
    private final List<EngineState> states = new ArrayList<>();
    private final List<StepMark> marks = new ArrayList<>();

    private StepMark mark(long inputSequence) {
        return new StepMark(new Position(engine.saveState().position().eventsRun(), engine.now()), inputSequence,
                states.size());
    }

    /** Takes {@code count} photos 300 units apart, the first one starting the history. */
    private SimulationHistory photos(int count, long limit) {
        SimulationHistory history = new SimulationHistory(limit);
        for (int photo = 0; photo < count; photo++) {
            StepMark mark = mark(photo);
            EngineState state = engine.saveState();
            if (photo == 0) {
                history.start(state, mark);
            } else {
                history.record(state, mark);
            }
            history.log(new LoggedInput(mark.position().eventsRun(), engine.now(), new SimulationInput.Interact("x")));
            states.add(state);
            marks.add(mark);
            engine.advance(300);
        }
        return history;
    }

    @Test
    void everyPhotoIsRebuiltAsItWasTaken() {
        SimulationHistory history = photos(6, LIMIT);

        assertThat(history.photoCount()).isEqualTo(6);
        for (int index = 0; index < 6; index++) {
            assertThat(history.photoMark(index)).isEqualTo(marks.get(index));
            assertThat(history.photoState(index)).isEqualTo(states.get(index));
        }
        assertThat(history.newestMark()).isEqualTo(marks.getLast());
        assertThat(history.oldestMark()).isEqualTo(marks.getFirst());
    }

    @Test
    void theNewestPhotoBeforeAPointIsFound() {
        SimulationHistory history = photos(4, LIMIT);

        assertThat(history.newestPhotoBefore(marks.get(2))).isEqualTo(1);
        StepMark justAfter = new StepMark(marks.get(2).position(), marks.get(2).inputSequence() + 1, 0);
        assertThat(history.newestPhotoBefore(justAfter)).isEqualTo(2);
        assertThat(history.newestPhotoBefore(marks.getFirst())).isEqualTo(-1);
    }

    @Test
    void theInputsAreNumberedInOrder() {
        SimulationHistory history = photos(3, LIMIT);

        assertThat(history.nextInputSequence()).isEqualTo(3);
        assertThat(history.input(1).orElseThrow().eventsRun()).isEqualTo(marks.get(1).position().eventsRun());
        assertThat(history.input(3)).isEmpty();
    }

    @Test
    void overTheLimitTheOldestPhotosAndTheirInputsGo() {
        long onePhoto = engine.saveState().estimatedBytes();
        SimulationHistory history = photos(10, onePhoto * 3);

        assertThat(history.bytes()).isLessThanOrEqualTo(history.limitBytes());
        assertThat(history.photoCount()).isLessThan(10);
        StepMark oldest = history.oldestMark();
        assertThat(oldest).isNotEqualTo(marks.getFirst());
        assertThat(history.input(0)).isEmpty();
        assertThat(history.input(oldest.inputSequence())).isPresent();
        int oldestIndex = marks.indexOf(oldest);
        assertThat(history.photoState(0)).isEqualTo(states.get(oldestIndex));
    }

    @Test
    void aSmallerLimitDropsOldPhotosAtOnce() {
        SimulationHistory history = photos(8, LIMIT);

        history.setLimitBytes(1);

        assertThat(history.photoCount()).isEqualTo(1);
        assertThat(history.photoState(0)).isEqualTo(states.getLast());
    }

    @Test
    void discardingAfterAPointDropsTheLaterPhotosAndInputs() {
        SimulationHistory history = photos(6, LIMIT);
        StepMark cursor = new StepMark(new Position(marks.get(3).position().eventsRun() + 5, 0), 4, 0);

        history.discardAfter(cursor);

        assertThat(history.photoCount()).isEqualTo(4);
        assertThat(history.newestMark()).isEqualTo(marks.get(3));
        assertThat(history.photoState(3)).isEqualTo(states.get(3));
        assertThat(history.photoState(0)).isEqualTo(states.getFirst());
        assertThat(history.nextInputSequence()).isEqualTo(4);
        assertThat(history.input(4)).isEmpty();
    }
}
