package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.FlipFlopType;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.machine.infer.InferenceCircuit.Signal;
import cl.almejo.vsim.core.machine.infer.InferenceCircuit.StateBit;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.truthtable.Column;
import cl.almejo.vsim.core.truthtable.CombinationalLoops;
import cl.almejo.vsim.core.truthtable.Preparation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

/**
 * The selection's circuit with every flip-flop cut open, so that what is left is combinational and a truth table
 * walks it: each flip-flop's Q becomes an input pin (its state bit, a column the walk sets) with a NOT on Q̅, and its
 * data pins become output columns read on their nets (what the flip-flop would take at the edge). The clocks go: with
 * the flip-flops cut they drive nothing, and a ticking clock would keep every row busy.
 * <p>
 * Columns: the state bits first, most significant first, then the inputs; out, the data pins of each flip-flop in
 * code order ({@link FlipFlopType#dataPins()} order), then the outputs. A row of the table is therefore
 * {@code code × inputs}, like the rows {@link StateWalk} reads.
 */
final class CutCircuit {

    /** Prefix of the ids of the parts the cut adds: a document id never has {@code :}. */
    private static final String PREFIX = "infer:";
    /** The net a data pin or an output connected to nothing is read on: it holds no part, so it reads Z. */
    private static final String UNCONNECTED_NET = PREFIX + "unconnected";

    private final InferenceCircuit circuit;
    private final ComponentTypeRegistry registry;
    private final List<FlatComponent> components = new ArrayList<>();
    private final List<FlatNet> nets = new ArrayList<>();

    private CutCircuit(InferenceCircuit circuit) {
        this.circuit = circuit;
        this.registry = circuit.registry();
    }

    /** {@code circuit} cut open. */
    static CutCircuit of(InferenceCircuit circuit) {
        CutCircuit cut = new CutCircuit(circuit);
        cut.build();
        return cut;
    }

    /** Whether gates feed back into themselves once the flip-flops are cut: a loop no flip-flop breaks. */
    boolean hasLoop() {
        return CombinationalLoops.exists(flat());
    }

    /** The truth table to walk: one row per state code and input combination. */
    Preparation.Ready ready(List<String> inputNames, List<String> outputNames) {
        List<Column> inputs = new ArrayList<>();
        List<StateBit> bits = circuit.stateBits();
        for (int index = 0; index < bits.size(); index++) {
            inputs.add(new Column(bits.get(index).name(), stateId(index), 1));
        }
        List<Signal> signals = circuit.inputs();
        for (int index = 0; index < signals.size(); index++) {
            inputs.add(new Column(inputNames.get(index), signals.get(index).component().id(), 1));
        }
        List<Column> outputs = new ArrayList<>();
        Map<String, String> outputNets = new HashMap<>();
        for (int index = 0; index < bits.size(); index++) {
            StateBit bit = bits.get(index);
            for (String pinName : bit.kind().dataPins()) {
                String key = PREFIX + index + ":" + pinName;
                outputs.add(new Column(pinName.toUpperCase(Locale.ROOT), key, 1));
                outputNets.put(key, circuit.netOf(bit.flipFlop(), bit.pin(pinName)).orElse(UNCONNECTED_NET));
            }
        }
        List<Signal> shown = circuit.outputs();
        for (int index = 0; index < shown.size(); index++) {
            FlatComponent component = shown.get(index).component();
            outputs.add(new Column(outputNames.get(index), component.id(), 1));
            outputNets.put(component.id(), circuit.netOf(component, 0).orElse(UNCONNECTED_NET));
        }
        return new Preparation.Ready(circuit.copy(), inputs, outputs, flat(), outputNets, false);
    }

    private FlatCircuit flat() {
        return new FlatCircuit(components, nets);
    }

    private static String stateId(int index) {
        return PREFIX + "q" + index;
    }

    private static String inverterId(int index) {
        return PREFIX + "nq" + index;
    }

    /**
     * The flip-flops and clocks out, a state bit (and a NOT for a used Q̅) in each flip-flop's place, the nets cut,
     * and a net of its own for a state bit whose Q went nowhere but whose Q̅ did.
     */
    private void build() {
        Set<String> removed = keepAllButFlipFlopsAndClocks();
        Map<FlatPinRef, FlatPinRef> replaced = new HashMap<>();
        Map<String, Integer> inverters = new HashMap<>();
        addStateBits(replaced, inverters);
        for (FlatNet net : circuit.flat().nets()) {
            nets.add(cutNet(net, removed, replaced, inverters));
        }
        addLoneStateBitNets(inverters);
    }

    /** Adds every part but the flip-flops and the clocks; the ids of those left out. */
    private Set<String> keepAllButFlipFlopsAndClocks() {
        Set<String> removed = new HashSet<>();
        for (FlatComponent component : circuit.flat().components()) {
            String typeId = component.type().id();
            if (SequentialTypes.FLIP_FLOPS.contains(typeId) || typeId.equals(StandardComponentTypes.CLOCK)) {
                removed.add(component.id());
            } else {
                components.add(component);
            }
        }
        return removed;
    }

    /**
     * Per flip-flop, the input pin of its state bit in place of Q and, when its Q̅ is used, a NOT in place of Q̅:
     * {@code replaced} maps the flip-flop's pins to theirs, {@code inverters} its id to the bit's index.
     */
    private void addStateBits(Map<FlatPinRef, FlatPinRef> replaced, Map<String, Integer> inverters) {
        List<StateBit> bits = circuit.stateBits();
        for (int index = 0; index < bits.size(); index++) {
            StateBit bit = bits.get(index);
            components.add(part(stateId(index), InterfacePins.INPUT_PIN, Map.of()));
            replaced.put(new FlatPinRef(bit.flipFlop().id(), bit.pin(SequentialTypes.OUTPUT_PIN)),
                    new FlatPinRef(stateId(index), 0));
            OptionalInt inverted = bit.optionalPin(SequentialTypes.NOT_OUTPUT_PIN);
            if (inverted.isPresent() && circuit.netOf(bit.flipFlop(), inverted.getAsInt()).isPresent()) {
                components.add(part(inverterId(index), StandardComponentTypes.BUFFER,
                        Map.of(StandardComponentTypes.NEGATE, true)));
                replaced.put(new FlatPinRef(bit.flipFlop().id(), inverted.getAsInt()),
                        new FlatPinRef(inverterId(index), 1));
                inverters.put(bit.flipFlop().id(), index);
            }
        }
    }

    /** A net joining a state bit to its NOT when the flip-flop's Q was on no net (only Q̅ was used). */
    private void addLoneStateBitNets(Map<String, Integer> inverters) {
        for (StateBit bit : circuit.stateBits()) {
            Integer index = inverters.get(bit.flipFlop().id());
            if (index != null && circuit.netOf(bit.flipFlop(), bit.pin(SequentialTypes.OUTPUT_PIN)).isEmpty()) {
                nets.add(new FlatNet(PREFIX + "qnet" + index,
                        List.of(new FlatPinRef(stateId(index), 0), new FlatPinRef(inverterId(index), 0)), 1, false));
            }
        }
    }

    /**
     * {@code net} without the pins of removed parts, a flip-flop's Q and Q̅ moved to the part that now drives them, and
     * the NOT's input added where Q is.
     */
    private static FlatNet cutNet(FlatNet net, Set<String> removed, Map<FlatPinRef, FlatPinRef> replaced,
                                  Map<String, Integer> inverters) {
        List<FlatPinRef> pins = new ArrayList<>();
        for (FlatPinRef pin : net.pins()) {
            FlatPinRef moved = replaced.get(pin);
            if (moved != null) {
                pins.add(moved);
                Integer inverter = inverters.get(pin.componentId());
                if (inverter != null && moved.componentId().equals(stateId(inverter))) {
                    pins.add(new FlatPinRef(inverterId(inverter), 0));
                }
            } else if (!removed.contains(pin.componentId())) {
                pins.add(pin);
            }
        }
        return new FlatNet(net.id(), pins, net.width(), net.widthMismatch(), net.aliases());
    }

    private FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        Component component = registry.require(typeId).newComponent(new ElementId(id), GridPoint.ORIGIN,
                Rotation.R0, parameters, "");
        return new FlatComponent(id, registry.typeOf(component), component.parameters());
    }
}
