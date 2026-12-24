package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GAME_BOY_CORE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.REGISTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;
import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState.Register;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The CPU made of parts and the Java core on one engine, each with a memory of its own and the same CLK, RST, IRQ and
 * DMA. Before every edge their pins have to be equal and after it their registers; the first difference fails.
 */
final class CoreComparison {

    /** More simulation times than half a cycle needs to be quiet: past them, it oscillates. */
    private static final int MOST_TIMES = 2_000;
    /** Drawing its sheets takes seconds, so it is done once. */
    private static final DefinitionBundle PARTS = PartsCpu.bundle();
    private static final int PIN_WIRE = 2;
    /** Where the CPU made of parts goes, below the Java core. */
    private static final int PARTS_ROW = 100;
    private static final int REGISTER_OUTPUT = 4;
    /** F is the high half of its byte in the Java core. */
    private static final int FLAGS_SHIFT = 4;

    /** The labels of the boxes that lead to each register of the CPU made of parts. */
    private static final Map<Register, List<String>> REGISTER_PATHS = new EnumMap<>(Map.of(
            Register.A, inBank("A"), Register.B, inBank("B"), Register.C, inBank("C"), Register.D, inBank("D"),
            Register.E, inBank("E"), Register.H, inBank("H"), Register.L, inBank("L"),
            Register.F, List.of("Registers", "Bank", "F"),
            Register.PC, List.of("Addresses", "Counter PC", "PC"),
            Register.SP, List.of("Addresses", "Pointer SP", "SP")));

    /** One of the two processors: its box, the pins that drive its inputs, the nets of its outputs and its 64 KB. */
    private record Side(Component box, Map<Net, Component> pins, Map<Net, String> outputNets, int[] memory) {
    }

    private final SimulationEngine engine = new SimulationEngine();
    private final Side core;
    private final Side parts;
    private final Map<Register, String> registerNets = new EnumMap<>(Register.class);
    private long cycles;
    /** Whether the video's copy owns the bus, and the byte it has on DI then. */
    private boolean busReleased;
    private int copyData = UNANSWERED;
    /** Every write outside, to undo them: the memories are not in the engine's history. */
    private final List<Written> journal = new ArrayList<>();
    private Runnable instantListener = () -> {
    };
    private long longestCycle;
    /** The Java core's state since the last edge, read once: a snapshot goes through every part. */
    private Sm83State state;

    /** What a byte of a memory held before it was written. */
    private record Written(int[] memory, int address, int before) {
    }

    /** Both start with the 64 KB of {@code memory}, everything at zero and PC at 0000. */
    CoreComparison(int[] memory) {
        CircuitBuilder builder = new CircuitBuilder("comparison");
        core = side(builder, builder.placeByBox(GAME_BOY_CORE, 0, 0, Rotation.R0, Map.of(
                GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_FROM_ZERO,
                GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.READ_FF,
                GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.YES), "Java"), memory);
        PARTS.all().forEach(builder::define);
        parts = side(builder, builder.placeByBox(SubcircuitTypes.typeIdOf(PARTS.root().id()), 0, PARTS_ROW,
                Rotation.R0, Map.of(), "Parts"), memory);
        CircuitDocument document = builder.document();
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        registry.addResolver(SubcircuitTypes.resolverFor(document));
        FlatCircuit flat = new CircuitFlattener(registry).flatten(document,
                new NetlistCompiler(registry).compile(document));
        for (Side side : List.of(core, parts)) {
            Sheet.CPU.outputs().forEach(net -> side.outputNets.put(net,
                    netOf(flat, side.pins.get(net).id().value(), 0)));
        }
        REGISTER_PATHS.forEach((register, labels) ->
                registerNets.put(register, netOf(flat, idOf(document, labels), REGISTER_OUTPUT)));
        engine.update(flat);
        driveBoth(Net.CLK, 0);
        driveBoth(Net.RST, 0);
        driveBoth(Net.INTERRUPT_REQUESTS, 0);
        driveBoth(Net.DMA, 0);
        settle();
    }

    private static List<String> inBank(String name) {
        return List.of("Registers", "Bank", name, "Register");
    }

    private static Side side(CircuitBuilder builder, Component box, int[] memory) {
        Map<Net, Component> pins = new EnumMap<>(Net.class);
        for (Net net : Sheet.CPU.pins()) {
            String type = Sheet.CPU.inputs().contains(net) ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN;
            pins.put(net, builder.attach(box, Sheet.CPU.pinIndex(net), type, Map.of(WIDTH, net.width()), "",
                    PIN_WIRE));
        }
        return new Side(box, pins, new EnumMap<>(Net.class), memory.clone());
    }

    private static String netOf(FlatCircuit flat, String componentId, int pinIndex) {
        FlatPinRef pin = new FlatPinRef(componentId, pinIndex);
        return flat.nets().stream().filter(net -> net.pins().contains(pin)).findFirst().orElseThrow().id();
    }

    /** The flat id of the register reached by going into the boxes labeled {@code labels}, the outer one first. */
    private String idOf(CircuitDocument document, List<String> labels) {
        String id = parts.box.id().value();
        List<Component> level = PARTS.root().body().components();
        for (String label : labels) {
            Component step = level.stream()
                    .filter(component -> component.label().equals(label) && (component.typeId().equals(REGISTER)
                            || SubcircuitTypes.definitionIdOf(component.typeId()).isPresent()))
                    .findFirst().orElseThrow(() -> new AssertionError("nothing labeled " + label));
            id = id + InstancePath.SEPARATOR + step.id().value();
            level = SubcircuitTypes.definitionIdOf(step.typeId()).flatMap(document::definition)
                    .map(definition -> definition.body().components()).orElse(List.of());
        }
        return id;
    }

    /** One cycle with IRQ, DMA and RST as given; they move while CLK is 0, before the edge that ends the cycle. */
    void cycle(int requests, boolean busReleased, boolean reset) {
        cycle(requests, busReleased, reset, () -> {
        });
    }

    /** A cycle in which RST is pressed and let go again after the edge, while CLK is still 1. */
    void cycleWithResetPressedWhileTheClockIsHigh() {
        cycle(0, false, false, () -> {
            driveBoth(Net.RST, 1);
            settle();
            driveBoth(Net.RST, 0);
            settle();
        });
    }

    /**
     * A cycle in which the copy takes or gives back the bus after the edge, while CLK is still 1, as the video does:
     * the pins of both CPUs have to follow at once.
     */
    void cycleWithDmaChangingWhileTheClockIsHigh(int requests, boolean releasedBefore, boolean releasedAfter) {
        cycle(requests, releasedBefore, false, () -> {
            busReleased = releasedAfter;
            driveBoth(Net.DMA, releasedAfter ? 1 : 0);
            settle();
            compareOutputs();
        });
    }

    /** A cycle whose edge makes IRQ {@code requests}, as one that writes to IF does: it moves with the outputs. */
    void cycleThatAsksAtItsEdge(int before, int requests) {
        this.busReleased = false;
        driveBoth(Net.INTERRUPT_REQUESTS, before);
        driveBoth(Net.DMA, 0);
        driveBoth(Net.RST, 0);
        settle();
        compareOutputs();
        write(core);
        write(parts);
        state = null;
        driveBoth(Net.CLK, 1);
        engine.runUntil(engine.now() + 1);
        driveBoth(Net.INTERRUPT_REQUESTS, requests);
        settle();
        cycles++;
        compareRegisters();
        driveBoth(Net.CLK, 0);
        settle();
    }

    private void cycle(int requests, boolean busReleased, boolean reset, Runnable whileTheClockIsHigh) {
        this.busReleased = busReleased;
        driveBoth(Net.INTERRUPT_REQUESTS, requests);
        driveBoth(Net.DMA, busReleased ? 1 : 0);
        driveBoth(Net.RST, reset ? 1 : 0);
        settle();
        compareOutputs();
        write(core);
        write(parts);
        state = null;
        driveBoth(Net.CLK, 1);
        long time = settle();
        cycles++;
        compareRegisters();
        whileTheClockIsHigh.run();
        driveBoth(Net.CLK, 0);
        settle();
        longestCycle = Math.max(longestCycle, time);
    }

    void run(int cycleCount) {
        for (int cycle = 0; cycle < cycleCount && !stoppedByProblem(); cycle++) {
            cycle(0, false, false);
        }
    }

    boolean stoppedByProblem() {
        return state().mode() == Sm83State.Mode.STOPPED_BY_PROBLEM;
    }

    Sm83State state() {
        if (state == null) {
            state = ((GameBoyCoreState) engine.snapshot().componentState(core.box.id().value())).state();
        }
        return state;
    }

    SimulationEngine engine() {
        return engine;
    }

    /** Has {@code listener} told every time the circuit and the memories are done with an instant. */
    void onInstant(Runnable listener) {
        instantListener = listener;
    }

    /** Every pin of both CPUs and every register of the parts, as they are now. */
    List<Value> signals() {
        List<Value> values = new ArrayList<>();
        Sheet.CPU.outputs().forEach(net -> values.add(output(core, net)));
        Sheet.CPU.outputs().forEach(net -> values.add(output(parts, net)));
        registerNets.values().forEach(net -> values.add(engine.netValue(net)));
        return values;
    }

    /** How many writes outside there were; {@link #undoWrites} goes back to one of these. */
    int writes() {
        return journal.size();
    }

    /** The memories as they were after {@code count} writes, and the Java core's state read again: for going back. */
    void undoWrites(int count) {
        while (journal.size() > count) {
            Written written = journal.removeLast();
            written.memory()[written.address()] = written.before();
        }
        state = null;
    }

    /** While the bus is released, the copy has {@code value} on DI, which neither CPU may take. */
    void copyPutsOnDataIn(int value) {
        copyData = value;
    }

    /** The Java core's pin {@code net} now; the parts' one is equal whenever a cycle has passed. */
    long output(Net net) {
        return output(core, net).bits();
    }

    /** The pin {@code net} of the CPU made of parts now, for where the two are known to differ. */
    long partsOutput(Net net) {
        return output(parts, net).bits();
    }

    /**
     * Starts again with {@code memory} in both, resetting the two CPUs. The high RAM of the CPU made of parts keeps
     * what it had, as real ones do: a program that reads it has to write it first ({@link ProgramImage}).
     */
    void load(int[] memory) {
        System.arraycopy(memory, 0, core.memory, 0, memory.length);
        System.arraycopy(memory, 0, parts.memory, 0, memory.length);
        cycle(0, false, true);
    }

    /** Whether everything both CPUs wrote outside is the same. */
    boolean sameMemories() {
        return Arrays.equals(core.memory, parts.memory);
    }

    /** The most simulation units from an edge to everything quiet, with a memory that answers at once. */
    long longestCycle() {
        return longestCycle;
    }

    private String where() {
        Sm83State state = state();
        return "in cycle " + cycles + ", " + state.instruction() + ", " + state.registers();
    }

    private void compareOutputs() {
        for (Net net : Sheet.CPU.outputs()) {
            Value expected = output(core, net);
            if (!output(parts, net).equals(expected)) {
                assertThat(output(parts, net)).as("%s %s", net.text(), where()).isEqualTo(expected);
            }
        }
    }

    private void compareRegisters() {
        state();
        registerNets.forEach((register, net) -> {
            Value value = engine.netValue(net);
            long actual = register == Register.F ? value.bits() << FLAGS_SHIFT : value.bits();
            if (!value.isFullyDefined() || actual != GameBoyCoreState.value(state, register)) {
                assertThat(value.toString()).as("%s after the edge %s", register, where())
                        .isEqualTo(Integer.toBinaryString(GameBoyCoreState.value(state, register)));
            }
        });
    }

    private Value output(Side side, Net net) {
        return engine.netValue(side.outputNets.get(net));
    }

    private boolean isOn(Side side, Net net) {
        return output(side, net).equals(Value.ONE);
    }

    private void write(Side side) {
        if (isOn(side, Net.WRITE)) {
            int address = (int) output(side, Net.ADDRESS_PINS).bits();
            journal.add(new Written(side.memory, address, side.memory[address]));
            side.memory[address] = (int) output(side, Net.DATA_OUT).bits();
        }
    }

    private void driveBoth(Net net, long number) {
        drive(core, net, Value.of(net.width(), number));
        drive(parts, net, Value.of(net.width(), number));
    }

    private void drive(Side side, Net net, Value value) {
        engine.setInput(side.pins.get(net).id().value(), value);
    }

    /** What is on DI: the byte at A while RD is 1, else the copy's byte if it owns the bus, else nothing. */
    private void answer(Side side) {
        Value address = output(side, Net.ADDRESS_PINS);
        boolean reads = isOn(side, Net.READ) && address.isFullyDefined();
        int otherwise = busReleased ? copyData : UNANSWERED;
        int answered = reads ? side.memory[(int) address.bits()] : otherwise;
        drive(side, Net.DATA_IN, answered == UNANSWERED ? Value.highImpedance(Net.DATA_IN.width())
                : Value.of(Net.DATA_IN.width(), answered));
    }

    /** A place of the memory where nobody answers. */
    static final int UNANSWERED = -1;

    /** Runs until nothing is left to happen, the memories answering all the time; returns how long it took. */
    private long settle() {
        long start = engine.now();
        for (int times = 0; engine.nextEventTime().isPresent(); times++) {
            if (times == MOST_TIMES) {
                throw new AssertionError("never quiet " + where());
            }
            engine.runUntil(engine.nextEventTime().getAsLong());
            answer(core);
            answer(parts);
            instantListener.run();
        }
        return engine.now() - start;
    }
}
