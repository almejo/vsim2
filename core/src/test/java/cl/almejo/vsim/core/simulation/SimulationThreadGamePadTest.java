package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** A game pad held and released through the simulation thread, as the editor does. */
class SimulationThreadGamePadTest {

    private final SimulationThread thread = new SimulationThread(new SimulationEngine(), () -> 0L);

    private FlatCircuit circuit() {
        ComponentType pad = StandardComponentTypes.registry().require(StandardComponentTypes.GAME_PAD);
        return new FlatCircuit(List.of(new FlatComponent("pad", pad, Map.of())),
                List.of(new FlatNet("buttons", List.of(new FlatPinRef("pad", 0)), 8, false)));
    }

    @Test
    void holdingButtonsWhilePausedIsAStepWithTheNetThatChanged() {
        thread.update(circuit());
        thread.tick();

        thread.holdButtons("pad", Value.of(8, 0b0001_0001));
        thread.tick();

        assertThat(thread.latestSnapshot().netValue("buttons")).isEqualTo(Value.of(8, 0b0001_0001));
        assertThat(thread.latestStep().orElseThrow().result().changedNets()).contains("buttons");

        thread.holdButtons("pad", Value.of(8, 0));
        thread.tick();
        assertThat(thread.latestSnapshot().netValue("buttons")).isEqualTo(Value.of(8, 0));
    }

    @Test
    void theAiSetsItLikeASwitchAndAPadThatIsGoneChangesNothing() {
        thread.update(circuit());
        thread.tick();

        thread.setInputs(Map.of("pad", Value.of(8, 0b11)));
        thread.holdButtons("gone", Value.of(8, 1));
        thread.tick();

        assertThat(thread.latestSnapshot().netValue("buttons")).isEqualTo(Value.of(8, 0b11));
    }
}
