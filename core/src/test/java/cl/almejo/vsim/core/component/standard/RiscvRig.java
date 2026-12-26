package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.RiscvCoreProblem;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * A «CPU RISC-V» with a real VSim ROM (0x0000–0x0FFF) and a RAM that writes single bytes (0x1000–0x1FFF) on its bus
 * and the same clock, driven by hand: the clock, RST and the three interrupts are input pins the test sets, and
 * «fighter», when asked for, is a driver on DI. Nothing answers from 0x2000 on. {@link #edge()} is one clock.
 */
final class RiscvRig {

    static final String CPU = "cpu";
    static final int RAM_BASE = 0x1000;
    private static final long SETTLE = 50;
    private static final int WORDS = 1024;

    private final SimulationEngine engine = new SimulationEngine();
    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final List<FlatComponent> components = new ArrayList<>();
    private final List<FlatNet> nets = new ArrayList<>();

    /** What a rig is made of. {@code program} are the words of the ROM from address 0. */
    record Setup(Map<String, Object> cpu, int[] program, boolean memories, boolean fighter,
                 Map<String, Object> ram, List<String> loose) {

        static Setup of(int... program) {
            return new Setup(Map.of(), program, true, false, Map.of(), List.of());
        }

        Setup cpuParameters(Map<String, Object> parameters) {
            return new Setup(parameters, program, memories, fighter, ram, loose);
        }

        /** DI has nobody but «fighter», which the test sets. */
        Setup drivenByHand() {
            return new Setup(cpu, program, false, true, ram, loose);
        }

        Setup ramParameters(Map<String, Object> parameters) {
            return new Setup(cpu, program, memories, fighter, parameters, loose);
        }

        /** Leaves the named inputs of the CPU unconnected. */
        Setup unconnected(String... pins) {
            return new Setup(cpu, program, memories, fighter, ram, List.of(pins));
        }
    }

    RiscvRig(Setup setup) {
        FlatComponent cpu = part(CPU, StandardComponentTypes.RISCV_CORE, setup.cpu());
        List<FlatPinRef> clock = new ArrayList<>(List.of(new FlatPinRef("clk", 0), pin(cpu, "CLK")));
        components.add(input("clk", 1));
        for (String name : List.of("RST", "EXT", "TMR", "SFT")) {
            components.add(input(name, 1));
            if (!setup.loose().contains(name)) {
                net(name, 1, new FlatPinRef(name, 0), pin(cpu, name));
            }
        }
        List<FlatPinRef> data = new ArrayList<>(List.of(pin(cpu, "DI")));
        List<FlatPinRef> address = new ArrayList<>(List.of(pin(cpu, "A")));
        List<FlatPinRef> write = new ArrayList<>(List.of(pin(cpu, "WR")));
        List<FlatPinRef> dataOut = new ArrayList<>(List.of(pin(cpu, "DO")));
        if (setup.memories()) {
            addMemories(setup, clock, address, data, write, dataOut);
        }
        if (setup.fighter()) {
            components.add(input("fighter", 32));
            data.add(new FlatPinRef("fighter", 0));
        }
        nets.add(new FlatNet("clock", clock, 1, false));
        nets.add(new FlatNet("address", address, 32, false));
        nets.add(new FlatNet("read", List.of(pin(cpu, "RD")), 1, false));
        nets.add(new FlatNet("write", write, 4, false));
        nets.add(new FlatNet("dataIn", data, 32, false));
        nets.add(new FlatNet("dataOut", dataOut, 32, false));
        nets.add(new FlatNet("halt", List.of(pin(cpu, "HALT")), 1, false));
        engine.update(new FlatCircuit(components, nets));
        engine.advance(SETTLE);
    }

    /** Edits the CPU's parameters while it runs, without letting any time pass. */
    void change(Map<String, Object> parameters) {
        FlatComponent changed = new FlatComponent(CPU,
                registry.require(StandardComponentTypes.RISCV_CORE).specializedFor(parameters), parameters);
        components.replaceAll(component -> component.id().equals(CPU) ? changed : component);
        engine.update(new FlatCircuit(components, nets));
    }

    private void addMemories(Setup setup, List<FlatPinRef> clock, List<FlatPinRef> address, List<FlatPinRef> data,
                             List<FlatPinRef> write, List<FlatPinRef> dataOut) {
        String contents = "@0 " + IntStream.of(setup.program()).mapToObj(word -> String.format("%08X", word))
                .collect(Collectors.joining(" "));
        FlatComponent rom = part("rom", StandardComponentTypes.ROM, Map.of(MemoryTypes.WORDS,
                String.valueOf(WORDS), MemoryTypes.WIDTH, 32, MemoryTypes.CONTENTS, contents));
        Map<String, Object> ramProperties = new HashMap<>(setup.ram());
        ramProperties.put(MemoryTypes.WORDS, String.valueOf(WORDS));
        ramProperties.put(MemoryTypes.WIDTH, 32);
        ramProperties.put(MemoryTypes.BYTE_WRITES, MemoryTypes.BYTE_WRITES_YES);
        FlatComponent ram = part("ram", StandardComponentTypes.RAM, ramProperties);
        FlatComponent splitter = part("split", StandardComponentTypes.BUS_SPLITTER, Map.of(
                StandardComponentTypes.WIDTH, 32, StandardComponentTypes.GROUPS, "2-11|12|13"));
        FlatComponent nor = part("nor", StandardComponentTypes.OR, Map.of(StandardComponentTypes.NEGATE, true));
        address.add(pin(splitter, 0));
        data.addAll(List.of(pin(rom, "Q"), pin(ram, "Q")));
        if (!MemoryTypes.WRITE_LEVEL.equals(setup.ram().get(MemoryTypes.WRITE))) {
            clock.add(pin(ram, "CLK"));
        }
        write.add(pin(ram, "WE"));
        dataOut.add(pin(ram, "D"));
        net("word", 10, pin(splitter, 1), pin(rom, "A"), pin(ram, "A"));
        net("ramSelect", 1, pin(splitter, 2), pin(ram, "CS"), pin(nor, 0));
        net("high", 1, pin(splitter, 3), pin(nor, 1));
        net("romSelect", 1, pin(nor, 2), pin(rom, "CS"));
    }

    private FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        ComponentType type = registry.require(typeId).specializedFor(parameters);
        FlatComponent component = new FlatComponent(id, type, parameters);
        components.add(component);
        return component;
    }

    private static FlatPinRef pin(FlatComponent component, String name) {
        return new FlatPinRef(component.id(), component.type().pinIndexOf(name).orElseThrow());
    }

    private static FlatPinRef pin(FlatComponent component, int index) {
        return new FlatPinRef(component.id(), index);
    }

    private void net(String id, int width, FlatPinRef... pins) {
        nets.add(new FlatNet(id, List.of(pins), width, false));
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
        set("clk", Value.ONE);
        set("clk", Value.ZERO);
    }

    void edges(int count) {
        for (int index = 0; index < count; index++) {
            edge();
        }
    }

    /** Runs edges until {@code instructions} instructions have begun. */
    void until(long instructions) {
        for (int index = 0; index < 200 && engine.instructionProgress(CPU).orElseThrow().begun() < instructions;
                index++) {
            edge();
        }
    }

    void set(String input, Value value) {
        engine.setInput(input, value);
        engine.advance(SETTLE);
    }

    Value net(String netId) {
        return engine.snapshot().netValue(netId);
    }

    VisibleState.RiscvCoreState shown() {
        return (VisibleState.RiscvCoreState) engine.snapshot().componentState(CPU);
    }

    int register(int index) {
        return shown().state().registers().get(index);
    }

    int ramWord(int address) {
        return (int) engine.memory("ram").orElseThrow().liveContents().word((address - RAM_BASE) / 4);
    }

    /** Every word of the RAM that is not 0, by its address. */
    Map<Integer, Integer> writtenRam() {
        Map<Integer, Integer> written = new TreeMap<>();
        for (int address = RAM_BASE; address < RAM_BASE + WORDS * 4; address += 4) {
            if (ramWord(address) != 0) {
                written.put(address, ramWord(address));
            }
        }
        return written;
    }

    List<RiscvCoreProblem> problems() {
        return engine.snapshot().problems().stream().filter(RiscvCoreProblem.class::isInstance)
                .map(RiscvCoreProblem.class::cast).toList();
    }
}
