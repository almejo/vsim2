package cl.almejo.vsim.ui.gamepad;

import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What a control holds is the union of what each hand holds: the mouse of a pane, the keys of a window. */
class HeldGamePadsTest {

    private static final String PAD = "pad";
    private static final Object MOUSE = "mouse";
    private static final Object KEYS = "keys";

    private final List<String> driven = new ArrayList<>();
    private final HeldGamePads held = new HeldGamePads((pad, value) -> driven.add(pad + "=" + value.bits()));

    private static FlatCircuit circuit(Map<String, Object> parameters) {
        return new FlatCircuit(List.of(new FlatComponent(PAD,
                StandardComponentTypes.registry().require(StandardComponentTypes.GAME_PAD), parameters)), List.of());
    }

    @Test
    void releasingOneHandLeavesWhatTheOtherHolds() {
        held.press(PAD, MOUSE, 4);
        held.press(PAD, KEYS, 4);
        held.press(PAD, KEYS, 0);
        held.release(KEYS, 4);
        held.releaseAll(KEYS);
        held.release(MOUSE, 4);

        assertThat(driven).containsExactly("pad=16", "pad=17", "pad=16", "pad=0");
    }

    @Test
    void releasingEverythingForgetsEveryHand() {
        held.press(PAD, MOUSE, 1);
        held.press(PAD, KEYS, 2);
        held.releaseEverything();
        held.release(MOUSE, 1);
        held.press(PAD, KEYS, 3);

        assertThat(driven).as("the button held before does not come back with the next one")
                .containsExactly("pad=2", "pad=6", "pad=0", "pad=8");
    }

    @Test
    void aControlChangedOrGoneLetsGoAndAMovedOneDoesNot() {
        held.follow(circuit(Map.of()));
        held.press(PAD, KEYS, 0);
        held.follow(circuit(Map.of()));
        assertThat(driven).containsExactly("pad=1");

        held.follow(circuit(Map.of(GamePadTypes.OUTPUT, GamePadTypes.PINS)));
        assertThat(driven).containsExactly("pad=1", "pad=0");

        held.press(PAD, KEYS, 1);
        held.follow(new FlatCircuit(List.of(), List.of()));
        assertThat(driven).containsExactly("pad=1", "pad=0", "pad=2", "pad=0");
    }
}
