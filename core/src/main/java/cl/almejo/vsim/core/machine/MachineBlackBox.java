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
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A component run as a black box, its pins driven and read by name: one instance of its definition alone, each input
 * pin driven by an input pin part and each output pin read by an output pin part. What «Comparar con»
 * ({@link ComponentComparison}) and the convert assistant's check ({@code ConversionVerifier}) run a component with the
 * machine's pins in; any definition works, a machine's too (it runs natively, not its body of pins).
 * <p>
 * {@link #of} flattens on the caller's thread (it reads the definitions); {@link #start} only reads the immutable flat
 * circuit and gives a run with an engine of its own, so it may be used on any thread.
 */
public final class MachineBlackBox {

    /** How far from its box an interface part sits. */
    private static final int STUB = 6;
    /** The one instance's id: the circuit holds nothing else with it, so any text does. */
    private static final ElementId COMPARED_ID = new ElementId("compared");
    /** Where the instance sits: far enough from the origin for the parts around it (6 away) to stay at x, y >= 0. */
    private static final GridPoint COMPARED_POSITION = new GridPoint(20, 20);

    private final FlatCircuit circuit;
    /** By input pin name: the part that drives it. */
    private final Map<String, String> inputParts;
    /** By output pin name: the net its part reads. */
    private final Map<String, String> outputNets;
    private final Map<String, Integer> widths;

    private MachineBlackBox(FlatCircuit circuit, Map<String, String> inputParts, Map<String, String> outputNets,
                            Map<String, Integer> widths) {
        this.circuit = circuit;
        this.inputParts = Map.copyOf(inputParts);
        this.outputNets = Map.copyOf(outputNets);
        this.widths = Map.copyOf(widths);
    }

    /**
     * {@code component} ready to run, flattened with the definitions of {@code definitions} it uses (nested ones
     * included; {@code component} itself need not be in it).
     */
    public static MachineBlackBox of(ComponentTypeRegistry registry, CircuitDocument definitions,
                                     ComponentDefinition component) {
        Objects.requireNonNull(component, "component");
        Component instance = new Component(COMPARED_ID, SubcircuitTypes.typeIdOf(component.id()), COMPARED_POSITION,
                Rotation.R0, Map.of(), "");
        CircuitDocument alone = new CircuitDocument();
        definitions.definitionsUsedBy(List.of(instance)).forEach(alone::putDefinition);
        alone.putDefinition(component);
        alone.add(instance);
        ComponentTypeRegistry aloneRegistry = registry.extendedWith(SubcircuitTypes.resolverFor(alone));
        List<InterfacePart> parts = addInterfaceParts(alone, aloneRegistry, instance, component);
        return compile(alone, aloneRegistry, parts);
    }

    /** The part that drives or reads pin {@code index} of the box: its pin, and the id of its part in the circuit. */
    private record InterfacePart(int index, PinSpec spec, ElementId partId) {

        boolean isInput() {
            return spec.direction() == PinDirection.INPUT;
        }
    }

    /** Adds one interface part, with its wire, to every pin of {@code component}. */
    private static List<InterfacePart> addInterfaceParts(CircuitDocument alone, ComponentTypeRegistry registry,
                                                         Component instance, ComponentDefinition component) {
        List<InterfacePart> parts = new ArrayList<>();
        List<DefinitionPin> pinout = component.pinout();
        for (int index = 0; index < pinout.size(); index++) {
            PinSpec pin = pinout.get(index).spec();
            boolean input = pin.direction() == PinDirection.INPUT;
            InterfacePart part = new InterfacePart(index, pin,
                    new ElementId((input ? "in-" : "out-") + index));
            addPart(alone, registry, instance, part, stub(pin.position(), component));
            parts.add(part);
        }
        return parts;
    }

    /** The black box of the circuit {@code alone}: its nets, flattened, with the pins of {@code parts} by name. */
    private static MachineBlackBox compile(CircuitDocument alone, ComponentTypeRegistry registry,
                                           List<InterfacePart> parts) {
        Netlist netlist = new NetlistCompiler(registry).compile(alone);
        FlatCircuit circuit = TruthTableScope.withoutTimeDiagrams(
                new CircuitFlattener(registry).flatten(alone, netlist));
        Map<String, String> inputs = new HashMap<>();
        Map<String, String> outputs = new HashMap<>();
        Map<String, Integer> widths = new HashMap<>();
        for (InterfacePart part : parts) {
            widths.put(part.spec().name(), part.spec().width());
            if (part.isInput()) {
                inputs.put(part.spec().name(), part.partId().value());
            } else {
                outputs.put(part.spec().name(), netlist.netIdOf(new PinRef(part.partId(), 0)));
            }
        }
        return new MachineBlackBox(circuit, inputs, outputs, widths);
    }

    /** Adds the part of {@code part} {@code offset} away from its pin of {@code instance}, with the wire between. */
    private static void addPart(CircuitDocument alone, ComponentTypeRegistry registry, Component instance,
                                InterfacePart part, GridPoint offset) {
        String typeId = part.isInput() ? InterfacePins.INPUT_PIN : InterfacePins.OUTPUT_PIN;
        Map<String, Object> parameters = Map.of(InterfacePins.WIDTH, part.spec().width());
        GridPoint pinPoint = registry.typeOf(instance).pinLocation(instance, part.index());
        GridPoint end = pinPoint.translate(offset.x(), offset.y());
        ComponentType type = registry.require(typeId);
        Component probe = type.newComponent(part.partId(), GridPoint.ORIGIN, Rotation.R0, parameters, "");
        GridPoint partPin = registry.typeOf(probe).pinLocation(probe, 0);
        alone.add(type.newComponent(part.partId(), new GridPoint(end.x() - partPin.x(), end.y() - partPin.y()),
                Rotation.R0, parameters, ""));
        alone.add(new Wire(new ElementId("wire-" + part.index()), pinPoint, end));
    }

    /** Where a part sits from the pin at {@code pin}: {@link #STUB} outward from its side of the box. */
    private static GridPoint stub(GridPoint pin, ComponentDefinition component) {
        if (pin.x() <= 0) {
            return new GridPoint(-STUB, 0);
        }
        if (pin.x() >= component.size().width()) {
            return new GridPoint(STUB, 0);
        }
        if (pin.y() <= 0) {
            return new GridPoint(0, -STUB);
        }
        return new GridPoint(0, STUB);
    }

    /** A new run of the component: an engine of its own with the circuit loaded, nothing driven yet. */
    public Run start() {
        SimulationEngine engine = new SimulationEngine();
        engine.update(circuit);
        return new Run(engine);
    }

    /** One run of the black box; its caller lets the engine settle after driving. */
    public final class Run {

        private final SimulationEngine engine;

        private Run(SimulationEngine engine) {
            this.engine = engine;
        }

        public SimulationEngine engine() {
            return engine;
        }

        /** Whether the component has the input pin {@code pinName}. */
        public boolean hasInput(String pinName) {
            return inputParts.containsKey(pinName);
        }

        /** The width of pin {@code pinName}. */
        public int width(String pinName) {
            return widths.get(pinName);
        }

        /** Drives input pin {@code pinName} with {@code value} (not settled). */
        public void set(String pinName, Value value) {
            engine.setInput(inputParts.get(pinName), value);
        }

        /** The value on output pin {@code pinName} now. */
        public Value value(String pinName) {
            return engine.netValue(outputNets.get(pinName));
        }
    }
}
