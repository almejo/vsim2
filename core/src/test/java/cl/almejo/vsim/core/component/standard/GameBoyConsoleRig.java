package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A Game Boy wired as the «Game Boy» example, but for its screen and its gamepad: a cartridge and a work RAM of real
 * VSim parts on the bus, and either the four loose parts or the DMG-CPU chip. The clock, RST and the gamepad's bus are
 * inputs the test sets, and so is «OTHER», a second driver of DI that is in Z until a test uses it. Both builds name
 * their nets the same ({@code A}, {@code DO}, {@code RD}, {@code WR}, {@code DI}, {@code D}, {@code WE}, {@code INI});
 * {@link #edge()} is one machine cycle.
 */
final class GameBoyConsoleRig {

    static final String CORE = "core";
    static final String VIDEO = "video";
    static final String SYSTEM = "system";
    static final String SOUND = "sound";
    static final String CHIP = "chip";
    static final String CARTRIDGE = "cartridge";
    static final String RAM = "ram";
    static final String CLOCK = "CLK";
    static final String RESET = "RST";
    static final String BUTTONS = "BOT";
    static final String OTHER = "OTHER";
    private static final long SETTLE = 50;
    private static final int WORDS = 65_536;
    /** Building the types is slow and they never change. */
    private static final ComponentTypeRegistry REGISTRY = StandardComponentTypes.registry();

    private record Wire(int width, List<FlatPinRef> pins) {
    }

    private final SimulationEngine engine = new SimulationEngine();
    private final Map<String, FlatComponent> components = new LinkedHashMap<>();
    private final Map<String, Wire> wires = new LinkedHashMap<>();

    private GameBoyConsoleRig(byte[] cartridge) {
        input(CLOCK, 1);
        input(RESET, 1);
        input(BUTTONS, 8);
        input(OTHER, 8);
        place(CARTRIDGE, StandardComponentTypes.GAME_BOY_CARTRIDGE, Map.of(MemoryTypes.CONTENTS,
                GameBoyCartridgeRig.contentsOf(cartridge).encode()));
        joinBus(CARTRIDGE);
        place(RAM, StandardComponentTypes.RAM, Map.of(MemoryTypes.WORDS, String.valueOf(WORDS), MemoryTypes.WIDTH, 8,
                StandardParameters.EDGE.name(), StandardParameters.RISING));
        join("A", 16, RAM, "A");
        join("DO", 8, RAM, "D");
        join("DI", 8, RAM, "Q");
        join("WR", 1, RAM, "WE");
        join("CS", 1, RAM, "CS");
        join(CLOCK, 1, RAM, "CLK");
        join("DI", 8, OTHER, "pin");
    }

    /** The console of the four loose parts, with the example's settings but «Lectura sin respuesta». */
    static GameBoyConsoleRig loose(byte[] cartridge, String unansweredRead) {
        GameBoyConsoleRig rig = new GameBoyConsoleRig(cartridge);
        rig.place(CORE, StandardComponentTypes.GAME_BOY_CORE, Map.of(
                GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_AFTER_BIOS,
                GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.YES,
                GameBoyCoreTypes.UNANSWERED_READ, unansweredRead));
        rig.place(VIDEO, StandardComponentTypes.GAME_BOY_VIDEO, Map.of());
        rig.place(SYSTEM, StandardComponentTypes.GAME_BOY_SYSTEM, Map.of());
        rig.place(SOUND, StandardComponentTypes.GAME_BOY_SOUND, Map.of());
        for (String part : List.of(CORE, VIDEO, SYSTEM, SOUND)) {
            rig.joinBus(part);
        }
        rig.join("DMA", 1, CORE, "DMA");
        rig.join("DMA", 1, VIDEO, "DMA");
        rig.join("IRQ", 5, CORE, "IRQ");
        rig.join("IRQ", 5, SYSTEM, "IRQ");
        rig.join("IACK", 5, CORE, "IACK");
        rig.join("IACK", 5, SYSTEM, "IACK");
        rig.join("BOOT", 1, CORE, "BOOT");
        rig.join("BOOT", 1, SYSTEM, "BOOT");
        rig.join("INT", 2, VIDEO, "INT");
        rig.join("INT", 2, SYSTEM, "INT");
        rig.join("DIV", 1, SYSTEM, "DIV");
        rig.join("DIV", 1, SOUND, "DIV");
        rig.join(BUTTONS, 8, SYSTEM, "BOT");
        rig.joinScreen(VIDEO);
        rig.decodeWorkRam();
        return rig.start();
    }

    /** The console of the DMG-CPU, whose CS is the work RAM's. */
    static GameBoyConsoleRig chip(byte[] cartridge, String unansweredRead) {
        GameBoyConsoleRig rig = new GameBoyConsoleRig(cartridge);
        rig.place(CHIP, StandardComponentTypes.DMG_CPU, Map.of(GameBoyCoreTypes.UNANSWERED_READ, unansweredRead));
        rig.joinBus(CHIP);
        rig.join("CS", 1, CHIP, "CS");
        rig.join(BUTTONS, 8, CHIP, "BOT");
        rig.joinScreen(CHIP);
        return rig.start();
    }

    /** Changes the chip's «Cara» now, as the editor does: another part takes the place of the running one. */
    void changeFace(String form) {
        change(CHIP, DmgCpuTypes.FORM, form);
    }

    /** Changes one property of {@code part} now, as the editor does: another takes the place of the running one. */
    void change(String part, String parameter, Object value) {
        FlatComponent running = components.get(part);
        Map<String, Object> parameters = new HashMap<>(running.parameters());
        parameters.put(parameter, value);
        place(part, running.type().id(), parameters);
        updateCircuit();
    }

    private void updateCircuit() {
        List<FlatNet> nets = new ArrayList<>();
        wires.forEach((name, wire) -> nets.add(new FlatNet(name, wire.pins(), wire.width(), false)));
        engine.update(new FlatCircuit(List.copyOf(components.values()), nets));
    }

    private GameBoyConsoleRig start() {
        updateCircuit();
        engine.setInput(OTHER, Value.highImpedance(8));
        engine.advance(SETTLE);
        return this;
    }

    private void place(String id, String typeId, Map<String, Object> parameters) {
        ComponentType type = REGISTRY.require(typeId).specializedFor(parameters);
        components.put(id, new FlatComponent(id, type, parameters));
    }

    private void input(String id, int width) {
        place(id, InterfacePins.INPUT_PIN, Map.of("value", "0", InterfacePins.WIDTH, width));
        if (!id.equals(OTHER)) {
            join(id, width, id, "pin");
        }
    }

    private void join(String net, int width, String component, String pin) {
        int index = components.get(component).type().pinIndexOf(pin).orElseThrow();
        wires.computeIfAbsent(net, name -> new Wire(width, new ArrayList<>())).pins()
                .add(new FlatPinRef(component, index));
    }

    private void joinBus(String part) {
        join(CLOCK, 1, part, "CLK");
        join(RESET, 1, part, "RST");
        join("A", 16, part, "A");
        join("DO", 8, part, "DO");
        join("DI", 8, part, "DI");
        join("RD", 1, part, "RD");
        join("WR", 1, part, "WR");
    }

    private void joinScreen(String part) {
        join("D", 16, part, "D");
        join("WE", 1, part, "WE");
        join("INI", 1, part, "INI");
    }

    /** The example's chip select of the work RAM: A15 AND A14 AND NOT A13. */
    private void decodeWorkRam() {
        place("gate", StandardComponentTypes.AND, Map.of("inputs", 3));
        place("not", StandardComponentTypes.BUFFER, Map.of(StandardComponentTypes.NEGATE, true));
        for (int bit = 13; bit <= 15; bit++) {
            String selector = "bit" + bit;
            place(selector, WiringTypes.BIT_SELECTOR, Map.of(WiringTypes.INPUT_WIDTH, 16,
                    WiringTypes.OUTPUT_WIDTH, 1));
            place("number" + bit, StandardComponentTypes.CONSTANT, Map.of(StandardComponentTypes.WIDTH, 4, "value",
                    String.valueOf(bit)));
            join("S" + bit, 4, "number" + bit, "out");
            join("S" + bit, 4, selector, "S");
            join("A", 16, selector, "in");
            join("A" + bit, 1, selector, "out");
        }
        join("A15", 1, "gate", "in0");
        join("A14", 1, "gate", "in1");
        join("A13", 1, "not", "in");
        join("notA13", 1, "not", "out");
        join("notA13", 1, "gate", "in2");
        join("CS", 1, "gate", "out");
    }

    SimulationEngine engine() {
        return engine;
    }

    void set(String input, Value value) {
        engine.setInput(input, value);
        engine.advance(SETTLE);
    }

    /** One machine cycle: the rising edge and the falling one, each settled. */
    void edge() {
        set(CLOCK, Value.ONE);
        set(CLOCK, Value.ZERO);
    }

    void edges(int count) {
        for (int index = 0; index < count; index++) {
            edge();
        }
    }

    Value net(String name) {
        return engine.netValue(name);
    }

    /** What the work RAM holds now, all 64 K of it: a write outside C000–DFFF would show too. */
    MemoryContents ram() {
        return engine.memory(RAM).orElseThrow().liveContents();
    }
}
