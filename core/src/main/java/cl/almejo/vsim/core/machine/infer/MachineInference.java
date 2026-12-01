package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.logic.ExpressionParser;
import cl.almejo.vsim.core.machine.MachineLimits;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.infer.InferenceCircuit.Signal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * «¿Qué máquina es?» (spec §1, Lógica ▸ on a selection): reads flip-flops and gates as the state machine they make.
 * The selection is the one «Crear componente desde selección» takes (a set of element ids of the document; empty: the
 * whole circuit). {@link #precheck} answers at once what stops it; {@link #infer} walks every state code with every
 * input and writes the machine. Both only read the document; call them on its thread (the walk itself may then take
 * a moment: at most 64 codes × 1 024 input combinations, within an event budget).
 */
public final class MachineInference {

    /** The most flip-flops read: 2⁶ = 64 states, a machine's limit. */
    public static final int MAXIMUM_FLIP_FLOPS = InferenceCircuit.MAXIMUM_FLIP_FLOPS;
    /** The most inputs read: a condition is minimized over them. */
    public static final int MAXIMUM_INPUTS = InferenceCircuit.MAXIMUM_INPUTS;

    private MachineInference() {
    }

    /**
     * What stops reading the selection as a machine, found without walking it: no flip-flop or more than
     * {@value #MAXIMUM_FLIP_FLOPS}, a part with a state of its own, no clock or several or a clock through gates, an
     * asynchronous pin driven by logic, no outputs, too many inputs or outputs, a pin of several bits, a loop without
     * a flip-flop. Empty when {@link #infer} can walk it.
     */
    public static List<InferenceObstacle> precheck(CircuitDocument document, Set<ElementId> selection,
                                                   ComponentTypeRegistry registry) {
        return InferenceCircuit.of(document, selection, registry).obstacles();
    }

    /**
     * The machine the selection is, its pins renamed by {@code names}; refused with the {@link #precheck} obstacles,
     * or with the first one walking the states found (an input or output that is not a 0 or a 1 in a state the
     * initial one reaches, an SR flip-flop told to set and reset at once, a walk too long).
     *
     * @throws IllegalArgumentException when a name in {@code names} is not a usable pin name or two names clash
     */
    public static InferenceResult infer(CircuitDocument document, Set<ElementId> selection,
                                        ComponentTypeRegistry registry, InferenceNames names) {
        Objects.requireNonNull(names, "names");
        InferenceCircuit circuit = InferenceCircuit.of(document, selection, registry);
        if (!circuit.obstacles().isEmpty()) {
            return new InferenceResult.Refused(circuit.obstacles());
        }
        List<String> defaultInputs = circuit.inputs().stream().map(Signal::name).toList();
        List<String> defaultOutputs = circuit.outputs().stream().map(Signal::name).toList();
        List<String> inputNames = renamed(defaultInputs, names.inputs());
        List<String> outputNames = renamed(defaultOutputs, names.outputs());
        requireUsable(inputNames, outputNames);
        StateWalk.Outcome outcome = StateWalk.walk(circuit, inputNames, outputNames);
        if (outcome instanceof StateWalk.Stopped stopped) {
            return new InferenceResult.Refused(List.of(stopped.obstacle()));
        }
        StateWalk.Walked walked = (StateWalk.Walked) outcome;
        int bits = circuit.stateBits().size();
        StateMachine assembled = MachineAssembly.assemble(walked, bits, inputNames, outputNames);
        StateMachine machine = circuit.risingEdge() ? assembled.withEdge(StateMachine.EDGE_RISING) : assembled;
        return new InferenceResult.Inferred(new InferredMachine(machine,
                MachineAssembly.unreachableStateIds(walked, bits), defaultInputs, defaultOutputs,
                circuit.stateBits().stream().map(InferenceCircuit.StateBit::name).toList()));
    }

    private static List<String> renamed(List<String> defaults, Map<String, String> chosen) {
        return defaults.stream().map(name -> chosen.getOrDefault(name, name).strip()).toList();
    }

    private static void requireUsable(List<String> inputNames, List<String> outputNames) {
        List<String> all = new ArrayList<>(inputNames);
        all.addAll(outputNames);
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : all) {
            if (!ExpressionParser.isName(name) || MachineLimits.isReserved(name)) {
                throw new IllegalArgumentException("not a usable pin name: " + name);
            }
            if (!seen.add(name)) {
                throw new IllegalArgumentException("pin name used twice: " + name);
            }
        }
    }
}
