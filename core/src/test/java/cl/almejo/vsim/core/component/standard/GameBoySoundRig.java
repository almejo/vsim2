package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A «Sonido Game Boy» whose every input is an input pin the test sets by hand (the clock, RST, the bus and DIV) and
 * whose output, DI, is a net to read. {@link #edge()} is one machine cycle.
 */
public final class GameBoySoundRig {

    public static final String SOUND = "sound";
    private static final long SETTLE = 50;

    private final SimulationEngine engine = new SimulationEngine();

    public GameBoySoundRig() {
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        ComponentType type = registry.require(StandardComponentTypes.GAME_BOY_SOUND).specializedFor(Map.of());
        List<FlatComponent> components = new ArrayList<>();
        components.add(new FlatComponent(SOUND, type, Map.of()));
        List<FlatNet> nets = new ArrayList<>();
        Map<String, Integer> inputs = new HashMap<>(Map.of("CLK", 1, "RST", 1, "A", 16, "DO", 8, "RD", 1, "WR", 1,
                "DIV", 1));
        for (Map.Entry<String, Integer> input : inputs.entrySet()) {
            Map<String, Object> parameters = new HashMap<>(Map.of("value", "0", InterfacePins.WIDTH,
                    input.getValue()));
            components.add(new FlatComponent(input.getKey(), registry.require(InterfacePins.INPUT_PIN)
                    .specializedFor(parameters), parameters));
            nets.add(net(type, input.getKey(), input.getValue(), List.of(new FlatPinRef(input.getKey(), 0))));
        }
        nets.add(net(type, "DI", 8, List.of()));
        engine.update(new FlatCircuit(components, nets));
        engine.advance(SETTLE);
    }

    private static FlatNet net(ComponentType type, String pin, int width, List<FlatPinRef> sources) {
        List<FlatPinRef> pins = new ArrayList<>(sources);
        pins.add(new FlatPinRef(SOUND, type.pinIndexOf(pin).orElseThrow()));
        return new FlatNet(pin, pins, width, false);
    }

    public SimulationEngine engine() {
        return engine;
    }

    void set(String input, long value) {
        engine.setInput(input, Value.of(engine.snapshot().netValue(input).width(), value));
        engine.advance(SETTLE);
    }

    /** Drives {@code input} with {@code value} as it is (Z, conflict), settled. */
    void set(String input, Value value) {
        engine.setInput(input, value);
        engine.advance(SETTLE);
    }

    Value net(String pin) {
        return engine.snapshot().netValue(pin);
    }

    /** One rising edge of the clock, then its falling edge, each settled. */
    void edge() {
        engine.setInput("CLK", Value.ONE);
        engine.advance(SETTLE);
        engine.setInput("CLK", Value.ZERO);
        engine.advance(SETTLE);
    }

    public void edges(int count) {
        for (int index = 0; index < count; index++) {
            edge();
        }
    }

    /** One write cycle: A, DO and WR up, the edge, WR down. */
    public void write(int address, int value) {
        set("A", address);
        set("DO", value);
        set("WR", 1);
        edge();
        set("WR", 0);
    }

    /** A read cycle's pins: A and RD up, settled; the byte DI shows is in {@code net("DI")}. */
    void present(int address) {
        set("A", address);
        set("RD", 1);
    }

    /** One falling edge of DIV: a tick of the frame sequencer. */
    public void dividerFalls() {
        set("DIV", 1);
        set("DIV", 0);
    }

    VisibleState.GameBoySoundState shown() {
        return (VisibleState.GameBoySoundState) engine.snapshot().componentState(SOUND);
    }
}
