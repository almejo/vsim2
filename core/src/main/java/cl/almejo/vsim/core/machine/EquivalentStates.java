package cl.almejo.vsim.core.machine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * The states of a machine that nobody could tell apart from outside: for every input they give the same outputs and
 * lead to states that cannot be told apart either (the classic partition refinement, on the behaviour the
 * {@link MachineEvaluator} gives, so two arrows written {@code ""} and {@code x'} that mean the same count as the same).
 * Moore ⇄ Mealy merges them after the outputs move to the arrows ({@link MachineKindChange#toMealy}).
 */
final class EquivalentStates {

    private EquivalentStates() {
    }

    /**
     * The classes of equivalent states, each in model order and the classes in the order of their first state. Every
     * state alone when the machine reads more inputs or gives more outputs than one table holds (a hand-made file).
     */
    static List<List<String>> classes(StateMachine machine) {
        List<MachineState> states = machine.states();
        List<String> inputs = machine.inputNamesUsed();
        List<String> outputs = outputNames(machine);
        if (inputs.size() > MachineLimits.MAXIMUM_INPUTS || outputs.size() > Long.SIZE) {
            return states.stream().map(state -> List.of(state.id())).toList();
        }
        Behaviour behaviour = Behaviour.of(machine, inputs, outputs);
        int[] classOf = numbered(states.size(), state -> new Row(behaviour.outputCodes[state]));
        while (true) {
            int[] current = classOf;
            int[] refined = numbered(states.size(), state -> behaviour.successorClasses(state, current));
            if (count(refined) == count(classOf)) {
                return grouped(states, refined);
            }
            classOf = refined;
        }
    }

    /** The machine's output pins and then any other name given a value, so no assigned output is overlooked. */
    private static List<String> outputNames(StateMachine machine) {
        List<String> names = new ArrayList<>(machine.outputNames());
        machine.outputNamesUsed().stream().filter(name -> !names.contains(name)).forEach(names::add);
        return names;
    }

    /** What every state does for every input combination: the outputs as bits and the next state's index. */
    private record Behaviour(long[][] outputCodes, int[][] next) {

        static Behaviour of(StateMachine machine, List<String> inputs, List<String> outputs) {
            List<MachineState> states = machine.states();
            Map<String, Integer> indexOf = new HashMap<>();
            for (int index = 0; index < states.size(); index++) {
                indexOf.put(states.get(index).id(), index);
            }
            int combinations = 1 << inputs.size();
            long[][] outputCodes = new long[states.size()][combinations];
            int[][] next = new int[states.size()][combinations];
            MachineEvaluator evaluator = MachineEvaluator.of(machine);
            for (int combination = 0; combination < combinations; combination++) {
                Map<String, Boolean> values = inputValues(inputs, combination);
                for (int state = 0; state < states.size(); state++) {
                    MachineEvaluator.MachineStep step = evaluator.next(states.get(state).id(), values).orElseThrow();
                    outputCodes[state][combination] = code(step.outputs(), outputs);
                    next[state][combination] = indexOf.get(step.nextStateId());
                }
            }
            return new Behaviour(outputCodes, next);
        }

        /** The state's own class followed by the class each input combination leads to. */
        Row successorClasses(int state, int[] classOf) {
            long[] values = new long[next[state].length + 1];
            values[0] = classOf[state];
            for (int combination = 0; combination < next[state].length; combination++) {
                values[combination + 1] = classOf[next[state][combination]];
            }
            return new Row(values);
        }
    }

    private static Map<String, Boolean> inputValues(List<String> inputs, int combination) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (int index = 0; index < inputs.size(); index++) {
            values.put(inputs.get(index), (combination >> index & 1) == 1);
        }
        return values;
    }

    private static long code(Map<String, Boolean> values, List<String> outputs) {
        long code = 0;
        for (int index = 0; index < outputs.size(); index++) {
            if (values.getOrDefault(outputs.get(index), false)) {
                code |= 1L << index;
            }
        }
        return code;
    }

    /** A class number per state: equal rows, equal numbers, numbered in the order of their first state. */
    private static int[] numbered(int states, IntFunction<Row> rowOf) {
        Map<Row, Integer> numbers = new HashMap<>();
        int[] classOf = new int[states];
        for (int state = 0; state < states; state++) {
            classOf[state] = numbers.computeIfAbsent(rowOf.apply(state), row -> numbers.size());
        }
        return classOf;
    }

    private static int count(int[] classOf) {
        return Arrays.stream(classOf).max().orElse(-1) + 1;
    }

    private static List<List<String>> grouped(List<MachineState> states, int[] classOf) {
        List<List<String>> classes = new ArrayList<>();
        for (int index = 0; index < count(classOf); index++) {
            classes.add(new ArrayList<>());
        }
        for (int state = 0; state < states.size(); state++) {
            classes.get(classOf[state]).add(states.get(state).id());
        }
        return classes.stream().map(List::copyOf).toList();
    }

    /** A row of numbers compared by value, the key of a class. */
    private static final class Row {

        private final long[] values;

        Row(long[] values) {
            this.values = values;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Row row && Arrays.equals(values, row.values);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(values);
        }
    }
}
