package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.memory.MemoryContents;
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
import java.util.TreeMap;

/**
 * A «Cartucho Game Boy» whose every input is an input pin the test sets by hand (CLK, RST, A, DI, RD, WR) and whose
 * DO is a net to read. {@link #edge()} is one machine cycle. The image is a small synthetic one, never a real game.
 */
final class GameBoyCartridgeRig {

    static final String CARTRIDGE = "cartridge";
    private static final long SETTLE = 50;

    private final SimulationEngine engine = new SimulationEngine();

    GameBoyCartridgeRig(byte[] image, String controller) {
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        Map<String, Object> parameters = new HashMap<>();
        parameters.put(MemoryTypes.CONTENTS, contentsOf(image).encode());
        parameters.put(GameBoyCartridgeTypes.CONTROLLER, controller);
        ComponentType type = registry.require(StandardComponentTypes.GAME_BOY_CARTRIDGE).specializedFor(parameters);
        List<FlatComponent> components = new ArrayList<>();
        components.add(new FlatComponent(CARTRIDGE, type, parameters));
        List<FlatNet> nets = new ArrayList<>();
        for (Map.Entry<String, Integer> input : Map.of("CLK", 1, "RST", 1, "A", 16, "DI", 8, "RD", 1, "WR", 1)
                .entrySet()) {
            Map<String, Object> pinParameters = new HashMap<>(Map.of("value", "0", InterfacePins.WIDTH,
                    input.getValue()));
            components.add(new FlatComponent(input.getKey(), registry.require(InterfacePins.INPUT_PIN)
                    .specializedFor(pinParameters), pinParameters));
            nets.add(net(type, input.getKey(), input.getValue(), List.of(new FlatPinRef(input.getKey(), 0))));
        }
        nets.add(net(type, "DO", 8, List.of()));
        engine.update(new FlatCircuit(components, nets));
        engine.advance(SETTLE);
    }

    static MemoryContents contentsOf(byte[] image) {
        TreeMap<Long, Long> words = new TreeMap<>();
        for (int address = 0; address < image.length; address++) {
            if (image[address] != 0) {
                words.put((long) address, (long) (image[address] & 0xFF));
            }
        }
        return MemoryContents.empty().withAll(words);
    }

    private static FlatNet net(ComponentType type, String pin, int width, List<FlatPinRef> sources) {
        List<FlatPinRef> pins = new ArrayList<>(sources);
        pins.add(new FlatPinRef(CARTRIDGE, type.pinIndexOf(pin).orElseThrow()));
        return new FlatNet(pin, pins, width, false);
    }

    SimulationEngine engine() {
        return engine;
    }

    void set(String input, long value) {
        engine.setInput(input, Value.of(engine.snapshot().netValue(input).width(), value));
        engine.advance(SETTLE);
    }

    void set(String input, Value value) {
        engine.setInput(input, value);
        engine.advance(SETTLE);
    }

    Value net(String pin) {
        return engine.snapshot().netValue(pin);
    }

    void edge() {
        engine.setInput("CLK", Value.ONE);
        engine.advance(SETTLE);
        engine.setInput("CLK", Value.ZERO);
        engine.advance(SETTLE);
    }

    /** One write cycle: A, DI and WR up, the edge, WR down. */
    void write(int address, int value) {
        set("A", address);
        set("DI", value);
        set("WR", 1);
        edge();
        set("WR", 0);
    }

    /** A read cycle's pins: A and RD up, settled; the byte DO shows is in {@code net("DO")}. */
    void present(int address) {
        set("A", address);
        set("RD", 1);
    }

    /** The byte a read of {@code address} gives. */
    long read(int address) {
        present(address);
        long value = net("DO").bits();
        set("RD", 0);
        return value;
    }

    VisibleState.GameBoyCartridgeState shown() {
        return (VisibleState.GameBoyCartridgeState) engine.snapshot().componentState(CARTRIDGE);
    }
}
