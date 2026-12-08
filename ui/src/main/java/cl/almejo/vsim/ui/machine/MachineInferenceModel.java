package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachinePinEdits;
import cl.almejo.vsim.core.machine.MachinePinEdits.Side;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.infer.InferredMachine;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * What the «¿Qué máquina es?» dialog edits before «Crear la máquina»: the names of the inputs and outputs (keyed by the
 * default ones the inference gave), the names of the states, «Mostrar estados inalcanzables» (off) and the «Reemplazar
 * la selección por la pieza» option. The machine to create is the inferred one with the names that can be applied,
 * without the states neither the reset nor the power-on reach unless the user shows them (a one-hot circuit read back
 * would otherwise bring every code that is not one-hot); the first name that cannot be applied is
 * {@link #problem() the problem} that blocks creating, said in words, and the last good name stays in the machine.
 */
final class MachineInferenceModel {

    private final InferredMachine inferred;
    private final Map<String, String> inputTexts = new HashMap<>();
    private final Map<String, String> outputTexts = new HashMap<>();
    private final Map<String, String> stateTexts = new HashMap<>();
    private final Map<String, String> simpleNames;
    private boolean replaceSelection;
    private boolean showUnreachable;
    private Optional<Computed> computed = Optional.empty();

    /** The machine with the names applied, and what stopped the first name that could not be. */
    private record Computed(StateMachine machine, Optional<String> problem) {
    }

    MachineInferenceModel(InferredMachine inferred) {
        this.inferred = Objects.requireNonNull(inferred, "inferred");
        this.simpleNames = simpleNames(inferred.machine());
    }

    /** The machine as it would be created now. */
    StateMachine machine() {
        return computed().machine();
    }

    /** The default names of the inputs, the ones the inference gave (a label, else x0, x1…). */
    List<String> inputDefaults() {
        return inferred.inputNames();
    }

    /** The default names of the outputs. */
    List<String> outputDefaults() {
        return inferred.outputNames();
    }

    /** What the input that the inference called {@code defaultName} is called now, as typed. */
    String inputName(String defaultName) {
        return inputTexts.getOrDefault(defaultName, defaultName);
    }

    void setInputName(String defaultName, String text) {
        inputTexts.put(defaultName, text);
        computed = Optional.empty();
    }

    String outputName(String defaultName) {
        return outputTexts.getOrDefault(defaultName, defaultName);
    }

    void setOutputName(String defaultName, String text) {
        outputTexts.put(defaultName, text);
        computed = Optional.empty();
    }

    /** What the state {@code stateId} is called now, as typed. */
    String stateName(String stateId) {
        return stateTexts.getOrDefault(stateId, simpleNames.get(stateId));
    }

    void setStateName(String stateId, String text) {
        stateTexts.put(stateId, text);
        computed = Optional.empty();
    }

    /**
     * The names the states arrive with: S0, S1, … in the order the machine reaches them from its initial state, then
     * the ones it never reaches (so the unreachable states continue the numbering), so no name clashes with a code.
     */
    private static Map<String, String> simpleNames(StateMachine machine) {
        Map<String, String> names = new HashMap<>();
        int number = 0;
        for (String stateId : reachingOrder(machine)) {
            names.put(stateId, "S" + number++);
        }
        return names;
    }

    /** The states in the order a walk from the initial one meets them (arrows in order), then the unreached. */
    private static List<String> reachingOrder(StateMachine machine) {
        Set<String> order = new LinkedHashSet<>();
        Deque<String> pending = new ArrayDeque<>();
        machine.initialStateId().ifPresent(initial -> {
            order.add(initial);
            pending.add(initial);
        });
        while (!pending.isEmpty()) {
            for (MachineTransition transition : machine.transitionsFrom(pending.poll())) {
                if (order.add(transition.toId())) {
                    pending.add(transition.toId());
                }
            }
        }
        machine.states().stream().map(MachineState::id).forEach(order::add);
        return List.copyOf(order);
    }

    /** What stops «Crear la máquina», in words (the first name that cannot be used); empty when it can be made. */
    Optional<String> problem() {
        return computed().problem();
    }

    /** Every state the inference found, shown or not, in the machine's order. */
    List<String> everyStateId() {
        return inferred.machine().states().stream().map(MachineState::id).toList();
    }

    /** The states no arrow leads to from the initial one: drawn dashed. */
    Set<String> unreachableStateIds() {
        return inferred.unreachableStateIds();
    }

    /** The flip-flops' values that {@code stateId} stands for, «Q1 Q0 = 10»: the code its id was made from. */
    String codeOf(String stateId) {
        String code = stateId.substring(1);
        return String.join(" ", inferred.stateBitNames()) + " = " + code;
    }

    /** Whether the states the reset never reaches are shown, and created. */
    boolean showsUnreachable() {
        return showUnreachable;
    }

    void setShowUnreachable(boolean show) {
        showUnreachable = show;
        computed = Optional.empty();
    }

    /** Whether {@code stateId} is in the machine as it would be created now. */
    boolean shows(String stateId) {
        return showUnreachable || !inferred.unreachableStateIds().contains(stateId);
    }

    boolean replaceSelection() {
        return replaceSelection;
    }

    void setReplaceSelection(boolean replace) {
        replaceSelection = replace;
    }

    private Computed computed() {
        if (computed.isEmpty()) {
            computed = Optional.of(compute());
        }
        return computed.get();
    }

    private Computed compute() {
        StateMachine machine = showUnreachable ? inferred.machine()
                : MachineEdits.without(inferred.machine(), inferred.unreachableStateIds(), Set.of());
        List<String> problems = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        for (MachineState state : machine.states()) {
            String wanted = stateName(state.id()).strip();
            Optional<String> key = wanted.isEmpty() ? Optional.of("machine.stateName.blank")
                    : taken.contains(wanted) ? Optional.of("machine.stateName.taken") : Optional.empty();
            if (key.isPresent()) {
                problems.add(Messages.format(key.get(), wanted));
            } else {
                taken.add(wanted);
                machine = MachineEdits.withStateName(machine, state.id(), wanted);
            }
        }
        machine = renamedPins(machine, Side.INPUT, inferred.inputNames(), inputTexts, problems);
        machine = renamedPins(machine, Side.OUTPUT, inferred.outputNames(), outputTexts, problems);
        return new Computed(machine, problems.stream().findFirst());
    }

    private static StateMachine renamedPins(StateMachine machine, Side side, List<String> defaults,
                                            Map<String, String> texts, List<String> problems) {
        StateMachine renamed = machine;
        for (String defaultName : defaults) {
            String typed = texts.getOrDefault(defaultName, defaultName).strip();
            if (typed.equals(defaultName)) {
                continue;
            }
            Optional<String> problem = typed.isEmpty() ? Optional.of(Messages.text("machine.pins.problem.empty"))
                    : MachinePinEdits.nameProblem(renamed, side, defaultName, typed)
                    .map(found -> MachinePinTable.describe(found, typed, side));
            if (problem.isPresent()) {
                problems.add(problem.get());
            } else {
                renamed = MachinePinEdits.renamed(renamed, side, defaultName, typed);
            }
        }
        return renamed;
    }
}
