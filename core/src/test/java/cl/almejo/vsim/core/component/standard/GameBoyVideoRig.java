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
 * A «Video Game Boy» on the engine, its bus driven by hand from input pins (the processor's A, RD, WR, DO; no core:
 * the core's DMA input is another task), its screen pins wired to a real «Pantalla de píxeles» of 160 × 144, 2 bits, 8
 * pixels per write, on the same clock; optionally a ROM answering DI from A for the DMA. {@link #edge()} is one
 * machine cycle.
 */
final class GameBoyVideoRig {

    static final String VIDEO = "video";
    static final String SCREEN = "screen";
    private static final long SETTLE = 50;

    private final SimulationEngine engine = new SimulationEngine();
    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    /** A rig whose ROM holds {@code romContents} (a ROM's contents text), or no ROM when it is null. */
    GameBoyVideoRig(String romContents) {
        List<FlatComponent> components = new ArrayList<>();
        List<FlatNet> nets = new ArrayList<>();
        FlatComponent video = part(VIDEO, StandardComponentTypes.GAME_BOY_VIDEO, Map.of());
        FlatComponent screen = part(SCREEN, StandardComponentTypes.PIXEL_SCREEN, Map.of(PixelScreenTypes.WIDTH, 160,
                PixelScreenTypes.HEIGHT, 144, PixelScreenTypes.BITS, "2", PixelScreenTypes.PIXELS_PER_WRITE, "8"));
        components.addAll(List.of(video, screen));
        Map<String, Integer> inputs = Map.of("clk", 1, "rst", 1, "address", 16, "read", 1, "write", 1, "dataOut", 8);
        inputs.forEach((id, width) -> components.add(input(id, width)));
        List<FlatPinRef> address = new ArrayList<>(List.of(new FlatPinRef("address", 0), pin(video, "A")));
        List<FlatPinRef> dataIn = new ArrayList<>(List.of(pin(video, "DI")));
        if (romContents != null) {
            FlatComponent rom = part("rom", StandardComponentTypes.ROM, Map.of(MemoryTypes.WORDS, "65536",
                    MemoryTypes.CONTENTS, romContents));
            components.add(rom);
            address.add(pin(rom, "A"));
            dataIn.add(pin(rom, "Q"));
        }
        nets.add(new FlatNet("clock", List.of(new FlatPinRef("clk", 0), pin(video, "CLK"), pin(screen, "CLK")), 1,
                false));
        nets.add(new FlatNet("reset", List.of(new FlatPinRef("rst", 0), pin(video, "RST")), 1, false));
        nets.add(new FlatNet("address", address, 16, false));
        nets.add(new FlatNet("read", List.of(new FlatPinRef("read", 0), pin(video, "RD")), 1, false));
        nets.add(new FlatNet("write", List.of(new FlatPinRef("write", 0), pin(video, "WR")), 1, false));
        nets.add(new FlatNet("dataOut", List.of(new FlatPinRef("dataOut", 0), pin(video, "DO")), 8, false));
        nets.add(new FlatNet("dataIn", dataIn, 8, false));
        nets.add(new FlatNet("dma", List.of(pin(video, "DMA")), 1, false));
        nets.add(new FlatNet("pixels", List.of(pin(video, "D"), pin(screen, "D")), 16, false));
        nets.add(new FlatNet("writeEnable", List.of(pin(video, "WE"), pin(screen, "WE")), 1, false));
        nets.add(new FlatNet("home", List.of(pin(video, "INI"), pin(screen, "INI")), 1, false));
        nets.add(new FlatNet("interrupts", List.of(pin(video, "INT")), 2, false));
        engine.update(new FlatCircuit(components, nets));
        engine.advance(SETTLE);
    }

    private FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        ComponentType type = registry.require(typeId).specializedFor(parameters);
        return new FlatComponent(id, type, parameters);
    }

    private static FlatPinRef pin(FlatComponent component, String name) {
        return new FlatPinRef(component.id(), component.type().pinIndexOf(name).orElseThrow());
    }

    private FlatComponent input(String id, int width) {
        Map<String, Object> parameters = new HashMap<>(Map.of("value", "0", InterfacePins.WIDTH, width));
        return new FlatComponent(id, registry.require(InterfacePins.INPUT_PIN).specializedFor(parameters),
                parameters);
    }

    SimulationEngine engine() {
        return engine;
    }

    /** One rising edge of the clock, then its falling edge, each settled. */
    void edge() {
        engine.setInput("clk", Value.ONE);
        engine.advance(SETTLE);
        engine.setInput("clk", Value.ZERO);
        engine.advance(SETTLE);
    }

    void edges(int count) {
        for (int index = 0; index < count; index++) {
            edge();
        }
    }

    void set(String input, Value value) {
        engine.setInput(input, value);
        engine.advance(SETTLE);
    }

    /** The processor's bus for the next edge: A, RD, WR and DO. */
    void bus(int address, boolean read, boolean write, int data) {
        set("address", Value.of(16, address));
        set("read", Value.of(read));
        set("write", Value.of(write));
        set("dataOut", Value.of(8, data));
    }

    /** Nothing on the bus: A still shows {@code address}, RD = WR = 0. */
    void idle() {
        set("read", Value.ZERO);
        set("write", Value.ZERO);
    }

    /** Writes {@code value} to {@code address} at the next edge, then leaves the bus idle. */
    void write(int address, int value) {
        bus(address, false, true, value);
        edge();
        idle();
    }

    /** What DI shows when the processor reads {@code address} now (the video answers during the cycle). */
    Value read(int address) {
        bus(address, true, false, 0);
        Value data = net("dataIn");
        idle();
        return data;
    }

    Value net(String netId) {
        return engine.snapshot().netValue(netId);
    }

    VisibleState.GameBoyVideoPartState shown() {
        return (VisibleState.GameBoyVideoPartState) engine.snapshot().componentState(VIDEO);
    }

    VisibleState.PixelScreenState screen() {
        return (VisibleState.PixelScreenState) engine.snapshot().componentState(SCREEN);
    }
}
