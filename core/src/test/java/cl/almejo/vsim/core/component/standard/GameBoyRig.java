package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentType;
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
 * A Núcleo Game Boy with a real VSim ROM (0000–7FFF) and RAM (8000–FFFF) on its bus and the same clock, driven by hand:
 * the clock, RST, IRQ and DMA are input pins the test sets, and «videoA» is a second driver on A, in Z until a test
 * plays the video's DMA with it. {@link #edge()} is one machine cycle.
 */
final class GameBoyRig {

    static final String CPU = "cpu";
    private static final long SETTLE = 50;
    private static final int WORDS = 65_536;

    private final SimulationEngine engine = new SimulationEngine();
    private final ComponentTypeHolder holder = new ComponentTypeHolder();

    /** Where the types come from: one registry for the rig. */
    private static final class ComponentTypeHolder {
        private final cl.almejo.vsim.core.component.ComponentTypeRegistry registry = StandardComponentTypes.registry();

        FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
            ComponentType type = registry.require(typeId).specializedFor(parameters);
            return new FlatComponent(id, type, parameters);
        }

        FlatPinRef pin(FlatComponent component, String name) {
            return new FlatPinRef(component.id(), component.type().pinIndexOf(name).orElseThrow());
        }
    }

    /**
     * A rig with the CPU's {@code parameters} and a ROM holding {@code program} from 0000 (hex bytes as in a ROM's
     * contents text), the RAM empty; {@code withMemories} false leaves DI with nobody to answer.
     */
    GameBoyRig(Map<String, Object> cpuParameters, String program, boolean withMemories) {
        this(cpuParameters, program, withMemories, -1);
    }

    /** As the other, and with an input pin driving {@code fighterValue} (0–255, none when negative) on DI too. */
    GameBoyRig(Map<String, Object> cpuParameters, String program, boolean withMemories, int fighterValue) {
        this(cpuParameters, program, withMemories, fighterValue, Map.of(StandardParameters.EDGE.name(),
                StandardParameters.RISING));
    }

    /** As the other, with the RAM's own {@code ramParameters} (its «Flanco» among them) beside its size. */
    GameBoyRig(Map<String, Object> cpuParameters, String program, boolean withMemories, int fighterValue,
               Map<String, Object> ramParameters) {
        this.ramParameters = Map.copyOf(ramParameters);
        List<FlatComponent> components = new ArrayList<>();
        List<FlatNet> nets = new ArrayList<>();
        FlatComponent cpu = holder.part(CPU, StandardComponentTypes.GAME_BOY_CORE, cpuParameters);
        components.add(cpu);
        for (Map.Entry<String, Integer> source : List.of(Map.entry("clk", 1), Map.entry("rst", 1),
                Map.entry("irq", 5),
                Map.entry("dma", 1))) {
            components.add(input(source.getKey(), source.getValue(), "0"));
        }
        List<FlatPinRef> clock = new ArrayList<>(List.of(new FlatPinRef("clk", 0), holder.pin(cpu, "CLK")));
        nets.add(new FlatNet("rst", List.of(new FlatPinRef("rst", 0), holder.pin(cpu, "RST")), 1, false));
        nets.add(new FlatNet("irq", List.of(new FlatPinRef("irq", 0), holder.pin(cpu, "IRQ")), 5, false));
        nets.add(new FlatNet("dma", List.of(new FlatPinRef("dma", 0), holder.pin(cpu, "DMA")), 1, false));
        nets.add(new FlatNet("boot", List.of(holder.pin(cpu, "BOOT")), 1, false));
        components.add(input("videoA", 16, "0"));
        List<FlatPinRef> address = new ArrayList<>(List.of(holder.pin(cpu, "A"), new FlatPinRef("videoA", 0)));
        List<FlatPinRef> data = new ArrayList<>(List.of(holder.pin(cpu, "DI")));
        if (withMemories) {
            addMemories(components, nets, cpu, clock, address, data, program);
        }
        if (fighterValue >= 0) {
            components.add(input("fighter", 8, "0"));
            data.add(new FlatPinRef("fighter", 0));
        }
        nets.add(new FlatNet("clock", clock, 1, false));
        nets.add(new FlatNet("address", address, 16, false));
        nets.add(new FlatNet("read", List.of(holder.pin(cpu, "RD")), 1, false));
        nets.add(new FlatNet("write", writePins(components, cpu), 1, false));
        nets.add(new FlatNet("dataIn", data, 8, false));
        nets.add(new FlatNet("dataOut", dataOutPins(components, cpu), 8, false));
        nets.add(new FlatNet("halt", List.of(holder.pin(cpu, "HALT")), 1, false));
        nets.add(new FlatNet("iack", List.of(holder.pin(cpu, "IACK")), 5, false));
        engine.update(new FlatCircuit(components, nets));
        if (withMemories) {
            engine.setInput("fifteen", Value.of(4, 15));
        }
        if (fighterValue >= 0) {
            engine.setInput("fighter", Value.of(8, fighterValue));
        }
        engine.setInput("videoA", Value.highImpedance(16));
        engine.advance(SETTLE);
    }

    private final Map<String, Object> ramParameters;
    private final List<FlatPinRef> extraWrite = new ArrayList<>();
    private final List<FlatPinRef> extraDataOut = new ArrayList<>();

    private List<FlatPinRef> writePins(List<FlatComponent> components, FlatComponent cpu) {
        List<FlatPinRef> pins = new ArrayList<>(List.of(holder.pin(cpu, "WR")));
        pins.addAll(extraWrite);
        return pins;
    }

    private List<FlatPinRef> dataOutPins(List<FlatComponent> components, FlatComponent cpu) {
        List<FlatPinRef> pins = new ArrayList<>(List.of(holder.pin(cpu, "DO")));
        pins.addAll(extraDataOut);
        return pins;
    }

    private void addMemories(List<FlatComponent> components, List<FlatNet> nets, FlatComponent cpu,
                             List<FlatPinRef> clock, List<FlatPinRef> address, List<FlatPinRef> data,
                             String program) {
        FlatComponent rom = holder.part("rom", StandardComponentTypes.ROM, Map.of(MemoryTypes.WORDS,
                String.valueOf(WORDS), MemoryTypes.CONTENTS, "@0 " + program));
        Map<String, Object> ramProperties = new HashMap<>(ramParameters);
        ramProperties.put(MemoryTypes.WORDS, String.valueOf(WORDS));
        FlatComponent ram = holder.part("ram", StandardComponentTypes.RAM, ramProperties);
        FlatComponent selector = holder.part("high", WiringTypes.BIT_SELECTOR, Map.of(WiringTypes.INPUT_WIDTH, 16,
                WiringTypes.OUTPUT_WIDTH, 1));
        FlatComponent inverter = holder.part("low", StandardComponentTypes.BUFFER, Map.of(
                StandardComponentTypes.NEGATE, true));
        FlatComponent fifteen = input("fifteen", 4, "0");
        components.addAll(List.of(rom, ram, selector, inverter, fifteen));
        address.addAll(List.of(holder.pin(rom, "A"), holder.pin(ram, "A"), holder.pin(selector, "in")));
        data.addAll(List.of(holder.pin(rom, "Q"), holder.pin(ram, "Q")));
        clock.add(holder.pin(ram, "CLK"));
        extraWrite.add(holder.pin(ram, "WE"));
        extraDataOut.add(holder.pin(ram, "D"));
        nets.add(new FlatNet("fifteen", List.of(new FlatPinRef("fifteen", 0), holder.pin(selector, "S")), 4, false));
        nets.add(new FlatNet("highBit", List.of(holder.pin(selector, "out"), holder.pin(ram, "CS"),
                holder.pin(inverter, "in")), 1, false));
        nets.add(new FlatNet("lowBit", List.of(holder.pin(inverter, "out"), holder.pin(rom, "CS")), 1, false));
    }

    private FlatComponent input(String id, int width, String value) {
        Map<String, Object> parameters = new HashMap<>(Map.of("value", value, InterfacePins.WIDTH, width));
        return new FlatComponent(id, holder.registry.require(InterfacePins.INPUT_PIN).specializedFor(parameters),
                parameters);
    }

    /** The word the RAM holds at {@code address} now. */
    int ramWord(int address) {
        return (int) engine.memory("ram").orElseThrow().liveContents().word(address);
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

    Value net(String netId) {
        return engine.snapshot().netValue(netId);
    }

    VisibleState.GameBoyCoreState shown() {
        return (VisibleState.GameBoyCoreState) engine.snapshot().componentState(CPU);
    }
}
