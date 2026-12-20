package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Play hacia atrás» shows the problems each instant had, also those that are not of the wiring: a Núcleo Game Boy
 * stopped because nobody answered its read is a problem of the simulation, with no net in conflict.
 */
class ReversePlaybackCoreProblemsTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final long SETTLE = 50;

    /** A core with a clock and nothing on DI: its first fetch finds nobody and stops it. */
    private static SimulationEngine stoppedCore() {
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        Map<String, Object> clockParameters = Map.of("value", "0", InterfacePins.WIDTH, 1);
        FlatComponent clock = new FlatComponent("clk", registry.require(InterfacePins.INPUT_PIN)
                .specializedFor(clockParameters), clockParameters);
        FlatComponent core = new FlatComponent("cpu", registry.require(StandardComponentTypes.GAME_BOY_CORE)
                .specializedFor(Map.of()), Map.of());
        int clockPin = core.type().pinIndexOf("CLK").orElseThrow();
        SimulationEngine engine = new SimulationEngine();
        engine.update(new FlatCircuit(List.of(clock, core), List.of(
                new FlatNet("clock", List.of(new FlatPinRef("clk", 0), new FlatPinRef("cpu", clockPin)), 1, false))));
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(SETTLE);
        engine.setInput("clk", Value.ONE);
        engine.advance(SETTLE);
        engine.setInput("clk", Value.ZERO);
        engine.advance(SETTLE);
        return engine;
    }

    @Test
    void goingBackAcrossTheMomentTheCoreStoppedShowsTheProblemsOfEachInstant() {
        SimulationEngine rewinding = stoppedCore();
        assertThat(rewinding.snapshot().problems()).isNotEmpty();
        List<SimulationSnapshot> rewound = new ArrayList<>();
        while (rewinding.rewind(RewindKind.EVENT).isPresent()) {
            rewound.add(rewinding.snapshot());
        }
        assertThat(rewound).anyMatch(snapshot -> snapshot.problems().isEmpty());
        SimulationEngine engine = stoppedCore();
        ReversePlayback playback = new ReversePlayback(engine, engine.engineHistory().orElseThrow(),
                engine.snapshot(), windows -> windows, PlaybackBuilder.Limits.DEFAULT);

        int shown = 0;
        while (stepBack(playback)) {
            assertThat(playback.snapshot().problems()).as("instant %d", shown)
                    .isEqualTo(rewound.get(shown).problems());
            shown++;
        }

        assertThat(shown).isEqualTo(rewound.size());
    }

    private static boolean stepBack(ReversePlayback playback) {
        while (true) {
            switch (playback.stepBack()) {
                case DONE -> {
                    return true;
                }
                case AT_THE_OLDEST -> {
                    return false;
                }
                case WAITING -> playback.buildAhead(() -> true);
            }
        }
    }
}
