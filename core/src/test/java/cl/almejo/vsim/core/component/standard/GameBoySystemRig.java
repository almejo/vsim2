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
 * A «Sistema Game Boy» whose every input is an input pin the test sets by hand (the clock, RST, the bus, IACK, INT,
 * BOT and, if asked for, BOOT) and whose outputs are nets to read. {@link #edge()} is one machine cycle.
 */
final class GameBoySystemRig {

    static final String SYSTEM = "system";
    private static final long SETTLE = 50;

    private final SimulationEngine engine = new SimulationEngine();

    /** A rig; {@code withBoot} false leaves BOOT unconnected. */
    GameBoySystemRig(boolean withBoot) {
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        ComponentType type = registry.require(StandardComponentTypes.GAME_BOY_SYSTEM).specializedFor(Map.of());
        List<FlatComponent> components = new ArrayList<>();
        components.add(new FlatComponent(SYSTEM, type, Map.of()));
        List<FlatNet> nets = new ArrayList<>();
        Map<String, Integer> inputs = new HashMap<>(Map.of("CLK", 1, "RST", 1, "A", 16, "DO", 8, "RD", 1, "WR", 1,
                "IACK", 5, "INT", 2, "BOT", 8));
        if (withBoot) {
            inputs.put("BOOT", 1);
        }
        for (Map.Entry<String, Integer> input : inputs.entrySet()) {
            Map<String, Object> parameters = new HashMap<>(Map.of("value", "0", InterfacePins.WIDTH,
                    input.getValue()));
            components.add(new FlatComponent(input.getKey(), registry.require(InterfacePins.INPUT_PIN)
                    .specializedFor(parameters), parameters));
            nets.add(net(type, input.getKey(), input.getValue(), List.of(new FlatPinRef(input.getKey(), 0))));
        }
        for (Map.Entry<String, Integer> output : Map.of("DI", 8, "IRQ", 5, "DIV", 1, "BIOS", 1).entrySet()) {
            nets.add(net(type, output.getKey(), output.getValue(), List.of()));
        }
        engine.update(new FlatCircuit(components, nets));
        engine.advance(SETTLE);
    }

    private static FlatNet net(ComponentType type, String pin, int width, List<FlatPinRef> sources) {
        List<FlatPinRef> pins = new ArrayList<>(sources);
        pins.add(new FlatPinRef(SYSTEM, type.pinIndexOf(pin).orElseThrow()));
        return new FlatNet(pin, pins, width, false);
    }

    SimulationEngine engine() {
        return engine;
    }

    void set(String input, long value) {
        int width = net(input).width();
        engine.setInput(input, Value.of(width, value));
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

    void edges(int count) {
        for (int index = 0; index < count; index++) {
            edge();
        }
    }

    /** One write cycle: A, DO and WR up, the edge, WR down. */
    void write(int address, int value) {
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

    VisibleState.GameBoySystemState shown() {
        return (VisibleState.GameBoySystemState) engine.snapshot().componentState(SYSTEM);
    }
}
