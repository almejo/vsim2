package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a sound chip makes reaches the listener of the simulation thread while the simulation runs, and only then: a
 * step, a rewind or a pause leaves it silent.
 */
class SimulationThreadSoundTest {

    private static final long MILLISECOND = 1_000_000L;
    private static final String CHIP = "chip";
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final AtomicLong nanos = new AtomicLong();
    private final SimulationThread thread = new SimulationThread(new SimulationEngine(), nanos::get);
    private final List<Map<String, int[]>> heard = new ArrayList<>();

    private void chipOnAClock() {
        thread.update(new FlatCircuit(List.of(
                new FlatComponent("k", STANDARD.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 2, "time-down", 3)),
                new FlatComponent(CHIP, STANDARD.require(StandardComponentTypes.GAME_BOY_SOUND), Map.of())),
                List.of(new FlatNet("clock", List.of(new FlatPinRef("k", 0), new FlatPinRef(CHIP, 0)), 1, false))));
        thread.setSoundListener(heard::add);
        thread.setSpeed(10_000);
    }

    private void tickAfter(long milliseconds) {
        nanos.addAndGet(milliseconds * MILLISECOND);
        thread.tick();
    }

    private int frameCount() {
        return heard.stream().mapToInt(frames -> frames.get(CHIP).length).sum();
    }

    @Test
    void whileItRunsTheListenerHearsTheChipsFrames() {
        chipOnAClock();
        thread.resume();
        tickAfter(0);
        tickAfter(10);
        tickAfter(10);

        assertThat(frameCount()).isPositive();
    }

    @Test
    void aStepAndAPauseAreSilent() {
        chipOnAClock();
        thread.pause();
        tickAfter(0);

        thread.step(100_000);
        for (int tick = 0; tick < 5; tick++) {
            tickAfter(10);
        }
        thread.advanceToNextEvent();
        tickAfter(10);

        assertThat(heard).isEmpty();
    }
}
