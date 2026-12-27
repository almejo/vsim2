package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Showing or hiding pins of a flip-flop while it runs: the bit it holds stays. */
class FlipFlopEditedWhileRunningTest {

    private static final int SETTLE = 5;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final SimulationEngine engine = new SimulationEngine();

    private FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, registry.require(typeId).specializedFor(parameters), parameters);
    }

    /** A flip-flop with these properties and an input on its PRE, when it has one; its other inputs are free. */
    private void update(String typeId, Map<String, Object> parameters) {
        FlatComponent flipFlop = part("flip", typeId, parameters);
        List<FlatPinRef> preset = new ArrayList<>(List.of(new FlatPinRef("preset", 0)));
        flipFlop.type().pinIndexOf(SequentialTypes.PRESET_PIN)
                .ifPresent(index -> preset.add(new FlatPinRef("flip", index)));
        int output = flipFlop.type().pinIndexOf(SequentialTypes.OUTPUT_PIN).orElseThrow();
        engine.update(new FlatCircuit(List.of(flipFlop, part("preset", InterfacePins.INPUT_PIN, Map.of())), List.of(
                new FlatNet("preset", preset, 1, false),
                new FlatNet("Q", List.of(new FlatPinRef("flip", output)), 1, false))));
        engine.advance(SETTLE);
    }

    private void pulsePreset() {
        engine.setInput("preset", Value.ONE);
        engine.advance(SETTLE);
        engine.setInput("preset", Value.ZERO);
        engine.advance(SETTLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {StandardComponentTypes.FLIP_FLOP_DATA, SequentialTypes.FLIP_FLOP_JK,
        SequentialTypes.FLIP_FLOP_T, SequentialTypes.FLIP_FLOP_SR})
    void hidingClearAndPresetKeepsTheBit(String typeId) {
        update(typeId, Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true));
        pulsePreset();
        assertThat(engine.netValue("Q")).isEqualTo(Value.ONE);

        update(typeId, Map.of(StandardComponentTypes.CLEAR_AND_PRESET, false));

        assertThat(engine.netValue("Q")).isEqualTo(Value.ONE);
    }

    @Test
    void hidingTheInvertedOutputKeepsTheBit() {
        update(StandardComponentTypes.FLIP_FLOP_DATA, Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true));
        pulsePreset();

        update(StandardComponentTypes.FLIP_FLOP_DATA, Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true,
                StandardComponentTypes.SHOW_INVERTED, false));

        assertThat(engine.netValue("Q")).isEqualTo(Value.ONE);
    }

    @Test
    void anotherDelayKeepsTheBit() {
        update(StandardComponentTypes.FLIP_FLOP_DATA, Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true));
        pulsePreset();

        update(StandardComponentTypes.FLIP_FLOP_DATA, Map.of(StandardComponentTypes.CLEAR_AND_PRESET, true,
                StandardComponentTypes.DELAY.name(), 3));

        assertThat(engine.netValue("Q")).isEqualTo(Value.ONE);
    }
}
