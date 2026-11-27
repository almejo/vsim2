package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.CircuitFlattener;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.truthtable.TruthTableScope;
import cl.almejo.vsim.core.value.BitState;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * «Comparar con» of the test mode: a component of the circuit with the same pins as the machine, run beside it in
 * its own small simulation (as a machine's test runs on a copy of the machine alone). Per column it gets what the
 * machine gets, {@link MachineTestRun}'s way: the column's inputs and {@code RST}, then the outputs are read just
 * before the machine's clock edge, and then that edge happens (a rising and a falling one, so the machine's own edge
 * is there). The component starts with {@code RST} up, so a circuit with an asynchronous reset begins in the machine's
 * initial state, as the machine does.
 * <p>
 * {@link #prepare} flattens on the caller's thread (it reads the document); {@link #run} only reads the immutable
 * flat circuit and drives an engine of its own, so it may run on any thread, never the EDT: a student's circuit can
 * be slow, or never settle ({@link #EVENT_BUDGET}).
 */
public final class ComponentComparison {

    /** Time units given to a change to settle: far over any delay a circuit of this size has. */
    static final long SETTLE = 200;
    /** Events one run may take in all; past it the remaining columns read as «no value». */
    static final long EVENT_BUDGET = 2_000_000;
    /** How far from its box an interface part sits. */
    private static final int STUB = 6;

    /** One driven input of the compared component: the part that drives it and its width. */
    private record InputPart(String componentId, int width) {
    }

    /** One read output of the compared component: the net its part reads and its width. */
    private record OutputPart(String netId, int width) {
    }

    /** Where a machine pin is on the compared component: the pin's name and the bit of it (0 for a one-bit pin). */
    private record PinBit(String pinName, int bit) {
    }

    /**
     * What the component gave: per column, per output pin id of the machine, 1 or 0 (an output pin without a value
     * in a column is absent: not driven, in conflict, or the run went over its budget).
     */
    public record Reading(List<Map<String, Boolean>> byColumn) {

        public Reading {
            byColumn = byColumn.stream().map(Map::copyOf).toList();
        }

        public int columns() {
            return byColumn.size();
        }

        /** The value of the machine's output {@code pinId} on the component in {@code column}, when it had one. */
        public Optional<Boolean> value(int column, String pinId) {
            return column < byColumn.size() ? Optional.ofNullable(byColumn.get(column).get(pinId)) : Optional.empty();
        }
    }

    private final StateMachine machine;
    private final FlatCircuit circuit;
    private final Map<String, InputPart> inputParts;
    private final Map<String, OutputPart> outputParts;

    private ComponentComparison(StateMachine machine, FlatCircuit circuit, Map<String, InputPart> inputParts,
                                Map<String, OutputPart> outputParts) {
        this.machine = machine;
        this.circuit = circuit;
        this.inputParts = inputParts;
        this.outputParts = outputParts;
    }

    /**
     * Whether {@code candidate} has exactly the pins of {@code machine}'s component: the same names, directions and
     * widths, as the machine's box shows them (its bus grouping included).
     */
    public static boolean matches(StateMachine machine, ComponentDefinition candidate) {
        Objects.requireNonNull(candidate, "candidate");
        return pinKeys(MachineBody.of(machine.withUsedNamesAdded()).pinout())
                .equals(pinKeys(candidate.pinout()));
    }

    private static Set<String> pinKeys(List<DefinitionPin> pinout) {
        return pinout.stream().map(pin -> pin.spec().direction() + " " + pin.spec().name() + " "
                + pin.spec().width()).collect(Collectors.toSet());
    }

    /**
     * Gets {@code compared} ready to run beside {@code machine}: one instance of it alone, each input pin driven by
     * an input pin part and each output pin read by an output pin part, flattened with the definitions of
     * {@code document} it uses. Empty when {@code compared} does not have the machine's pins ({@link #matches}).
     */
    public static Optional<ComponentComparison> prepare(ComponentTypeRegistry registry, CircuitDocument document,
                                                        StateMachine machine, ComponentDefinition compared) {
        StateMachine pinned = machine.withUsedNamesAdded();
        if (!matches(pinned, compared)) {
            return Optional.empty();
        }
        Component instance = new Component(new ElementId("compared"), SubcircuitTypes.typeIdOf(compared.id()),
                new GridPoint(20, 20), Rotation.R0, Map.of(), "");
        CircuitDocument alone = new CircuitDocument();
        document.definitionsUsedBy(List.of(instance)).forEach(alone::putDefinition);
        alone.add(instance);
        ComponentTypeRegistry aloneRegistry = registry.extendedWith(SubcircuitTypes.resolverFor(alone));
        Map<String, InputPart> inputs = new LinkedHashMap<>();
        Map<String, PinRef> outputPins = new LinkedHashMap<>();
        Map<String, Integer> outputWidths = new LinkedHashMap<>();
        List<DefinitionPin> pinout = compared.pinout();
        for (int index = 0; index < pinout.size(); index++) {
            DefinitionPin pin = pinout.get(index);
            boolean input = pin.spec().direction() == PinDirection.INPUT;
            ElementId partId = new ElementId((input ? "in-" : "out-") + index);
            addPart(alone, aloneRegistry, instance, index, pin.spec(), compared, partId);
            if (input) {
                inputs.put(pin.spec().name(), new InputPart(partId.value(), pin.spec().width()));
            } else {
                outputPins.put(pin.spec().name(), new PinRef(partId, 0));
                outputWidths.put(pin.spec().name(), pin.spec().width());
            }
        }
        Netlist netlist = new NetlistCompiler(aloneRegistry).compile(alone);
        FlatCircuit circuit = TruthTableScope.withoutTimeDiagrams(
                new CircuitFlattener(aloneRegistry).flatten(alone, netlist));
        Map<String, OutputPart> outputs = new LinkedHashMap<>();
        outputPins.forEach((name, part) -> outputs.put(name, new OutputPart(netlist.netForPin(part)
                .map(net -> net.id().value()).orElse("p:" + part.componentId() + "#0"), outputWidths.get(name))));
        return Optional.of(new ComponentComparison(pinned, circuit, inputs, outputs));
    }

    /** Adds the interface part of pin {@code index} of {@code instance}, with the wire that joins it to the pin. */
    private static void addPart(CircuitDocument alone, ComponentTypeRegistry registry, Component instance, int index,
                                PinSpec pin, ComponentDefinition compared, ElementId partId) {
        boolean input = pin.direction() == PinDirection.INPUT;
        String typeId = input ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN;
        Map<String, Object> parameters = Map.of(InterfacePins.WIDTH, pin.width());
        GridPoint pinPoint = registry.typeOf(instance).pinLocation(instance, index);
        GridPoint end = pinPoint.translate(stub(pin.position(), compared, true), stub(pin.position(), compared, false));
        ComponentType type = registry.require(typeId);
        Component probe = type.newComponent(partId, GridPoint.ORIGIN, Rotation.R0, parameters, "");
        GridPoint offset = registry.typeOf(probe).pinLocation(probe, 0);
        alone.add(type.newComponent(partId, new GridPoint(end.x() - offset.x(), end.y() - offset.y()), Rotation.R0,
                parameters, ""));
        alone.add(new Wire(new ElementId("wire-" + index), pinPoint, end));
    }

    /** How far (in x when {@code horizontal}, else in y) a part sits from the pin: outward from its side of the box. */
    private static int stub(GridPoint pin, ComponentDefinition compared, boolean horizontal) {
        if (pin.x() <= 0) {
            return horizontal ? -STUB : 0;
        }
        if (pin.x() >= compared.size().width()) {
            return horizontal ? STUB : 0;
        }
        if (pin.y() <= 0) {
            return horizontal ? 0 : -STUB;
        }
        return horizontal ? 0 : STUB;
    }

    /**
     * Runs {@code test} on the component: the machine's inputs and {@code RST} per column, outputs read before each
     * edge. Not on the EDT.
     */
    public Reading run(MachineTest test) {
        Objects.requireNonNull(test, "test");
        SimulationEngine engine = new SimulationEngine();
        List<Map<String, Boolean>> readings = new ArrayList<>();
        engine.runWithEventBudget(EVENT_BUDGET, () -> runColumns(engine, test, readings));
        while (readings.size() < test.columns().size()) {
            readings.add(Map.of()); // the budget ran out: no value for the columns left
        }
        return new Reading(readings);
    }

    private void runColumns(SimulationEngine engine, MachineTest test, List<Map<String, Boolean>> readings) {
        engine.update(circuit);
        engine.advance(SETTLE);
        drive(engine, MachineLimits.CLOCK, 0);
        drive(engine, MachineLimits.RESET, 1); // power-on: a circuit with an asynchronous reset starts in S0
        for (TestColumn column : test.columns()) {
            drive(engine, MachineLimits.RESET, column.reset() ? 1 : 0);
            inputBits(column).forEach((pinName, bits) -> drive(engine, pinName, bits));
            readings.add(outputs(engine));
            drive(engine, MachineLimits.CLOCK, 1);
            drive(engine, MachineLimits.CLOCK, 0);
        }
    }

    private void drive(SimulationEngine engine, String pinName, long bits) {
        InputPart part = inputParts.get(pinName);
        if (part != null) {
            engine.setInput(part.componentId(), Value.of(part.width(), bits));
            engine.advance(SETTLE);
        }
    }

    /** The column's inputs as the component's pins take them: by pin name, a bus pin's bits together. */
    private Map<String, Long> inputBits(TestColumn column) {
        Map<String, Long> bits = new LinkedHashMap<>();
        for (MachinePin pin : machine.inputs()) {
            PinBit place = placeOf(MachinePinEdits.Side.INPUT, machine, pin);
            bits.merge(place.pinName(), column.input(pin.id()) ? 1L << place.bit() : 0L, (before, bit) -> before | bit);
        }
        return bits;
    }

    private Map<String, Boolean> outputs(SimulationEngine engine) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (MachinePin pin : machine.outputs()) {
            PinBit place = placeOf(MachinePinEdits.Side.OUTPUT, machine, pin);
            OutputPart part = outputParts.get(place.pinName());
            Value value = engine.netValue(part.netId());
            BitState state = value.bit(place.bit());
            if (state == BitState.ONE) {
                values.put(pin.id(), true);
            } else if (state == BitState.ZERO) {
                values.put(pin.id(), false);
            }
        }
        return values;
    }

    /** Where {@code pin} is on the machine's box: its own pin, or a bit of the side's bus pin. */
    private static PinBit placeOf(MachinePinEdits.Side side, StateMachine machine, MachinePin pin) {
        if (!MachineBody.isBus(machine, side)) {
            return new PinBit(pin.name(), 0);
        }
        return new PinBit(MachineBody.busName(machine, side), machine.pins(side).indexOf(pin));
    }
}
