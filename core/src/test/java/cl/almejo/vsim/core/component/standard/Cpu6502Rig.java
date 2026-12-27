package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.simulation.Cpu6502Problem;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A «CPU 6502 (W65C02S)» with every pin shown, a VSim RAM (0000–7FFF) and ROM (8000–FFFF) on its one D, as a user joins
 * them: PHI2 straight to the RAM's CLK, RWB through a NOT to its WE, A15 choosing the chip. The inputs are pins the
 * test sets, all at 1. The program is at 8000, IRQB goes to 9000 and NMIB to A000.
 */
final class Cpu6502Rig {

    static final String CPU = "cpu";
    private static final long SETTLE = 50;
    private static final String WORDS = "65536";
    private static final String VECTORS = " @FFFA 00 A0 00 80 00 90";
    private static final List<String> INPUTS = List.of("PHI2", "RESB", "IRQB", "NMIB", "RDY", "SOB", "BE");
    private static final List<String> OUTPUTS = List.of("SYNC", "VPB", "MLB");

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final SimulationEngine engine = new SimulationEngine();
    private final List<FlatComponent> components = new ArrayList<>();
    private final List<FlatNet> nets = new ArrayList<>();
    private int clashes;

    /** A rig running {@code program}, a ROM's contents text that starts at 8000, with its reset still to do. */
    Cpu6502Rig(String program) {
        this(program, true, Map.of());
    }

    /** As the other, with the RAM's own {@code ramParameters}, or with nobody on D. */
    Cpu6502Rig(String program, boolean withMemories, Map<String, Object> ramParameters) {
        FlatComponent cpu = part(CPU, StandardComponentTypes.CPU_6502, Map.of(Cpu6502Types.ALL_PINS, true));
        List<FlatPinRef> clock = new ArrayList<>(List.of(pin(cpu, "PHI2"), input("PHI2", 1, "0")));
        List<FlatPinRef> address = new ArrayList<>(List.of(pin(cpu, "A")));
        List<FlatPinRef> data = new ArrayList<>(List.of(pin(cpu, "D")));
        List<FlatPinRef> readWrite = new ArrayList<>(List.of(pin(cpu, "RWB")));
        for (String name : INPUTS.subList(1, INPUTS.size())) {
            net(name, 1, pin(cpu, name), input(name, 1, "1"));
        }
        for (String name : OUTPUTS) {
            net(name, 1, pin(cpu, name));
        }
        if (withMemories) {
            FlatComponent rom = part("rom", StandardComponentTypes.ROM, Map.of(MemoryTypes.WORDS, WORDS,
                    MemoryTypes.CONTENTS, "@8000 " + program + VECTORS));
            Map<String, Object> ramSettings = new HashMap<>(ramParameters);
            ramSettings.putAll(Map.of(MemoryTypes.WORDS, WORDS, MemoryTypes.DATA, MemoryTypes.DATA_SHARED));
            FlatComponent ram = part("ram", StandardComponentTypes.RAM, ramSettings);
            FlatComponent high = part("high", WiringTypes.BIT_SELECTOR, Map.of(WiringTypes.INPUT_WIDTH, 16,
                    WiringTypes.OUTPUT_WIDTH, 1));
            FlatComponent low = not("low");
            FlatComponent write = not("write");
            address.addAll(List.of(pin(rom, "A"), pin(ram, "A"), pin(high, "in")));
            data.addAll(List.of(pin(rom, "Q"), pin(ram, "D")));
            if (ram.type().pinIndexOf("CLK").isPresent()) {
                clock.add(pin(ram, "CLK"));
            }
            readWrite.add(pin(write, "in"));
            net("fifteen", 4, pin(high, "S"), input("fifteen", 4, "0"));
            net("high", 1, pin(high, "out"), pin(rom, "CS"), pin(low, "in"));
            net("low", 1, pin(low, "out"), pin(ram, "CS"));
            net("write", 1, pin(write, "out"), pin(ram, "WE"));
        }
        nets.add(new FlatNet("PHI2", clock, 1, false));
        nets.add(new FlatNet("A", address, 16, false));
        nets.add(new FlatNet("D", data, 8, false));
        nets.add(new FlatNet("RWB", readWrite, 1, false));
        engine.update(new FlatCircuit(components, nets));
        if (withMemories) {
            engine.setInput("fifteen", Value.of(4, 15));
        }
        settle();
    }

    private FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        FlatComponent part = new FlatComponent(id, registry.require(typeId).specializedFor(parameters), parameters);
        components.add(part);
        return part;
    }

    /**
     * Gives the CPU {@code parameters} now, as the editor does: another part takes the place of the running one. The
     * wires of the pins it no longer has stay where they are, without it.
     */
    void change(Map<String, Object> parameters) {
        FlatComponent changed = new FlatComponent(CPU, registry.require(StandardComponentTypes.CPU_6502)
                .specializedFor(parameters), parameters);
        components.replaceAll(component -> component.id().equals(CPU) ? changed : component);
        int pinCount = changed.type().pinCount();
        List<FlatNet> joined = nets.stream().map(net -> new FlatNet(net.id(), net.pins().stream()
                .filter(pin -> !pin.componentId().equals(CPU) || pin.pinIndex() < pinCount).toList(), net.width(),
                false)).filter(net -> !net.pins().isEmpty()).toList();
        engine.update(new FlatCircuit(components, joined));
    }

    private FlatComponent not(String id) {
        return part(id + "Gate", StandardComponentTypes.BUFFER, Map.of(StandardComponentTypes.NEGATE, true));
    }

    private FlatPinRef input(String id, int width, String value) {
        return new FlatPinRef(part(id, InterfacePins.INPUT_PIN, Map.of("value", value, InterfacePins.WIDTH, width))
                .id(), 0);
    }

    private static FlatPinRef pin(FlatComponent component, String name) {
        return new FlatPinRef(component.id(), component.type().pinIndexOf(name).orElseThrow());
    }

    private void net(String id, int width, FlatPinRef... pins) {
        nets.add(new FlatNet(id, List.of(pins), width, false));
    }

    /** Lets every delay pass, one unit at a time, counting the instants with two drivers against each other. */
    private void settle() {
        for (int unit = 0; unit < SETTLE; unit++) {
            engine.advance(1);
            clashes += engine.snapshot().problems().stream().anyMatch(ShortCircuit.class::isInstance) ? 1 : 0;
        }
    }

    /** One cycle: PHI2 goes up and comes down. */
    void cycle() {
        set("PHI2", Value.ONE);
        set("PHI2", Value.ZERO);
    }

    void cycles(int count) {
        for (int index = 0; index < count; index++) {
            cycle();
        }
    }

    void set(String input, Value value) {
        engine.setInput(input, value);
        settle();
    }

    /** Changes two inputs at the same instant, {@code first} seen first. */
    void setTogether(String first, Value firstValue, String second, Value secondValue) {
        engine.setInput(first, firstValue);
        engine.setInput(second, secondValue);
        settle();
    }

    /** Lowers {@code input} and brings it back, with PHI2 where it is. */
    void pulse(String input) {
        set(input, Value.ZERO);
        set(input, Value.ONE);
    }

    Value net(String id) {
        return engine.snapshot().netValue(id);
    }

    long bits(String id) {
        return net(id).bits();
    }

    int ram(int address) {
        return (int) engine.memory("ram").orElseThrow().liveContents().word(address);
    }

    int clashes() {
        return clashes;
    }

    Cpu6502State shown() {
        return (Cpu6502State) engine.snapshot().componentState(CPU);
    }

    /** What is wrong with the CPU now. */
    List<Cpu6502Problem> problems() {
        List<Cpu6502Problem> found = new ArrayList<>();
        for (Problem problem : engine.snapshot().problems()) {
            if (problem instanceof Cpu6502Problem cpu) {
                found.add(cpu);
            }
        }
        return found;
    }

    SimulationEngine engine() {
        return engine;
    }
}
