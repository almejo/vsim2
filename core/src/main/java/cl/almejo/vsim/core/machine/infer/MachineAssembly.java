package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Minimizer;
import cl.almejo.vsim.core.logic.TermText;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.infer.StateWalk.Step;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Writes what {@link StateWalk} found as a machine: one state per code (all kept, the unreachable ones flagged), the
 * all-zero code initial; an output that depends only on the state is a Moore output of the states where it is 1, any
 * other one a Mealy output of the arrows where it is 1 (an output not assigned is 0). From each state, one arrow per
 * target (and per Mealy outputs it gives), its condition the minimized sum of products of the input combinations that
 * take it, in the notation of «Circuito desde expresiones»; a state with a single arrow for every input gets an arrow
 * without condition («otherwise»). The states stand on a ring in the order the initial state reaches them, so a
 * counter is drawn as its cycle.
 */
final class MachineAssembly {

    /** Room along the ring for each state (its diameter is 80) and the arrows' conditions between them. */
    private static final double STATE_GAP = 160;
    /** The smallest ring, so that two or three states are not drawn on top of each other's arrows. */
    private static final double MINIMUM_RADIUS = 120;
    /** The minimized column's name: never an input name, which is always a valid name. */
    private static final String CONDITION_COLUMN = "?";

    private final StateWalk.Walked walk;
    private final int bits;
    private final List<String> inputNames;
    private final List<String> outputNames;
    private final int combinations;
    private final boolean[] moore;

    private MachineAssembly(StateWalk.Walked walk, int bits, List<String> inputNames, List<String> outputNames) {
        this.walk = walk;
        this.bits = bits;
        this.inputNames = inputNames;
        this.outputNames = outputNames;
        this.combinations = 1 << inputNames.size();
        this.moore = new boolean[outputNames.size()];
        for (int output = 0; output < outputNames.size(); output++) {
            moore[output] = dependsOnlyOnTheState(output);
        }
    }

    /** The machine of {@code walk} over {@code bits} flip-flops, with these pin names. */
    static StateMachine assemble(StateWalk.Walked walk, int bits, List<String> inputNames, List<String> outputNames) {
        return new MachineAssembly(walk, bits, inputNames, outputNames).machine();
    }

    /** The ids of the states the initial one does not reach. */
    static Set<String> unreachableStateIds(StateWalk.Walked walk, int bits) {
        Set<String> unreachable = new HashSet<>();
        for (int code = 0; code < 1 << bits; code++) {
            if (!walk.reachedInOrder().contains(code)) {
                unreachable.add(StateWalk.stateId(code, bits));
            }
        }
        return unreachable;
    }

    private StateMachine machine() {
        List<MachineState> states = new ArrayList<>();
        List<MachineTransition> transitions = new ArrayList<>();
        Map<Integer, DiagramPoint> positions = ringPositions();
        for (int code = 0; code < 1 << bits; code++) {
            states.add(new MachineState(StateWalk.stateId(code, bits), StateWalk.stateName(code, bits),
                    positions.get(code), mooreOutputs(code)));
            addArrows(code, transitions);
        }
        return new StateMachine(states, transitions, Optional.of(StateWalk.stateId(0, bits)), inputNames,
                outputNames, false, false, StateMachine.EDGE_FALLING, List.of());
    }

    private Optional<Step> step(int code, int combination) {
        return walk.steps().get(code * combinations + combination);
    }

    private boolean dependsOnlyOnTheState(int output) {
        for (int code = 0; code < 1 << bits; code++) {
            Set<Boolean> values = new HashSet<>();
            for (int combination = 0; combination < combinations; combination++) {
                step(code, combination).ifPresent(found -> values.add(found.outputs().get(output)));
            }
            if (values.size() > 1) {
                return false;
            }
        }
        return true;
    }

    private List<OutputAssignment> mooreOutputs(int code) {
        Optional<Step> any = Optional.empty();
        for (int combination = 0; combination < combinations && any.isEmpty(); combination++) {
            any = step(code, combination);
        }
        if (any.isEmpty()) {
            return List.of();
        }
        return ones(any.get(), true);
    }

    /** The outputs {@code step} sets to 1 among the Moore ones ({@code mooreSide}) or the Mealy ones. */
    private List<OutputAssignment> ones(Step step, boolean mooreSide) {
        List<OutputAssignment> assignments = new ArrayList<>();
        for (int output = 0; output < outputNames.size(); output++) {
            if (moore[output] == mooreSide && step.outputs().get(output)) {
                assignments.add(new OutputAssignment(outputNames.get(output), true));
            }
        }
        return assignments;
    }

    /** An arrow's target and the Mealy outputs it gives: the rows that share them share the arrow. */
    private record ArrowKey(int nextCode, List<OutputAssignment> outputs) {
    }

    private void addArrows(int code, List<MachineTransition> transitions) {
        Map<ArrowKey, List<Integer>> arrows = new LinkedHashMap<>();
        for (int combination = 0; combination < combinations; combination++) {
            int row = combination;
            step(code, combination).ifPresent(found -> arrows.computeIfAbsent(
                    new ArrowKey(found.nextCode(), ones(found, false)), key -> new ArrayList<>()).add(row));
        }
        boolean otherwise = arrows.size() == 1 && arrows.values().iterator().next().size() == combinations;
        arrows.forEach((key, rows) -> transitions.add(new MachineTransition("t" + (transitions.size() + 1),
                StateWalk.stateId(code, bits), StateWalk.stateId(key.nextCode(), bits),
                otherwise ? "" : condition(rows), key.outputs())));
    }

    /** The minimized sum of products of the input combinations {@code rows}: {@code x·y' + z}. */
    private String condition(List<Integer> rows) {
        List<LogicValue> column = new ArrayList<>(Collections.nCopies(combinations, LogicValue.ZERO));
        rows.forEach(row -> column.set(row, LogicValue.ONE));
        TruthTableSpec spec = new TruthTableSpec("", inputNames, List.of(CONDITION_COLUMN), List.of(column));
        Minimization minimization = Minimizer.minimize(spec, Minimization.Form.SUM_OF_PRODUCTS);
        return TermText.typedRightSide(Minimization.Form.SUM_OF_PRODUCTS, minimization.outputs().getFirst().terms(),
                inputNames);
    }

    /** Each code's place on a ring, the reached states first in the order they are reached, from the top. */
    private Map<Integer, DiagramPoint> ringPositions() {
        List<Integer> order = new ArrayList<>(walk.reachedInOrder());
        for (int code = 0; code < 1 << bits; code++) {
            if (!order.contains(code)) {
                order.add(code);
            }
        }
        double radius = Math.max(MINIMUM_RADIUS, STATE_GAP * order.size() / (2 * Math.PI));
        Map<Integer, DiagramPoint> positions = new LinkedHashMap<>();
        for (int index = 0; index < order.size(); index++) {
            double angle = -Math.PI / 2 + 2 * Math.PI * index / order.size();
            positions.put(order.get(index), new DiagramPoint(radius + radius * Math.cos(angle),
                    radius + radius * Math.sin(angle)));
        }
        return positions;
    }
}
