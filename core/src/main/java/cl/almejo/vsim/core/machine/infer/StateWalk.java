package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.logic.Bit;
import cl.almejo.vsim.core.machine.infer.InferenceCircuit.StateBit;
import cl.almejo.vsim.core.machine.infer.InferenceObstacle.Kind;
import cl.almejo.vsim.core.truthtable.BudgetedTruthTable;
import cl.almejo.vsim.core.truthtable.Preparation;
import cl.almejo.vsim.core.truthtable.Row;
import cl.almejo.vsim.core.truthtable.TruthTableEvaluator;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Walks every state code with every input (spec §1: «like the truth table»): the cut circuit's table
 * ({@link CutCircuit}) gives, for each row, what the flip-flops' data pins and the outputs read, and each flip-flop's
 * kind turns its data into the next code. The states the all-zero code reaches (power-on reset) must give a 0 or a 1
 * everywhere; a row of a state nobody reaches that does not is left out (that state then stays for that input).
 */
final class StateWalk {

    /**
     * Events all rows may take together: 64 states × 1 024 input combinations of a few hundred gates settle well
     * within it; a circuit that does not is refused rather than keeping the dialog waiting.
     */
    static final long EVENT_BUDGET = 20_000_000;

    /** One row read: the code it leads to and each output's bit. */
    record Step(int nextCode, List<Boolean> outputs) {

        Step {
            outputs = List.copyOf(outputs);
        }
    }

    /** What the walk gives: the steps or why there are none. */
    sealed interface Outcome permits Walked, Stopped {
    }

    /**
     * {@code steps} has one entry per row ({@code code × combinations + combination}), empty where an unreachable
     * state's row gave no code; {@code reachedInOrder} lists the codes the all-zero code reaches, in the order a
     * breadth-first walk meets them.
     */
    record Walked(List<Optional<Step>> steps, List<Integer> reachedInOrder) implements Outcome {

        Walked {
            steps = List.copyOf(steps);
            reachedInOrder = List.copyOf(reachedInOrder);
        }
    }

    record Stopped(InferenceObstacle obstacle) implements Outcome {
    }

    /** A row read: its step, or the obstacle it shows. */
    private record RowReading(Optional<Step> step, Optional<InferenceObstacle> obstacle) {
    }

    private final InferenceCircuit circuit;
    private final List<String> outputNames;
    private final int combinations;

    private StateWalk(InferenceCircuit circuit, List<String> outputNames) {
        this.circuit = circuit;
        this.outputNames = outputNames;
        this.combinations = 1 << circuit.inputs().size();
    }

    static Outcome walk(InferenceCircuit circuit, List<String> inputNames, List<String> outputNames) {
        return new StateWalk(circuit, outputNames).run(CutCircuit.of(circuit).ready(inputNames, outputNames));
    }

    /** {@code S} and the code in binary, one digit per flip-flop: {@code S01}. */
    static String stateName(int code, int bits) {
        return "S" + digits(code, bits);
    }

    /** The id of the state of {@code code}: {@code s01}. */
    static String stateId(int code, int bits) {
        return "s" + digits(code, bits);
    }

    private static String digits(int code, int bits) {
        StringBuilder text = new StringBuilder(Integer.toBinaryString(code));
        while (text.length() < bits) {
            text.insert(0, '0');
        }
        return text.toString();
    }

    private Outcome run(Preparation.Ready ready) {
        BudgetedTruthTable table = TruthTableEvaluator.evaluateWithin(ready, ready.rowCount(), EVENT_BUDGET);
        if (table.truncated() || table.budgetExceeded()
                || table.table().rows().stream().anyMatch(row -> !row.settled())) {
            return new Stopped(InferenceObstacle.of(Kind.TOO_SLOW));
        }
        List<RowReading> readings = new ArrayList<>();
        List<Row> rows = table.table().rows();
        for (int index = 0; index < rows.size(); index++) {
            readings.add(read(index, rows.get(index)));
        }
        List<Integer> reached = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        Deque<Integer> pending = new ArrayDeque<>();
        seen.add(0);
        pending.add(0);
        while (!pending.isEmpty()) {
            int code = pending.removeFirst();
            reached.add(code);
            for (int combination = 0; combination < combinations; combination++) {
                RowReading reading = readings.get(code * combinations + combination);
                if (reading.obstacle().isPresent()) {
                    return new Stopped(reading.obstacle().get());
                }
                int next = reading.step().orElseThrow().nextCode();
                if (seen.add(next)) {
                    pending.addLast(next);
                }
            }
        }
        return new Walked(readings.stream().map(RowReading::step).toList(), reached);
    }

    private RowReading read(int index, Row row) {
        int code = index / combinations;
        List<StateBit> bits = circuit.stateBits();
        String state = stateName(code, bits.size());
        List<Value> values = row.outputs();
        int column = 0;
        int nextCode = 0;
        for (int bitIndex = 0; bitIndex < bits.size(); bitIndex++) {
            StateBit bit = bits.get(bitIndex);
            List<Boolean> data = new ArrayList<>();
            for (String pinName : bit.kind().dataPins()) {
                Optional<Boolean> value = bitOf(values.get(column++));
                if (value.isEmpty()) {
                    return refused(InferenceObstacle.of(Kind.UNDEFINED_FLIP_FLOP_INPUT,
                            displayed(pinName), bit.name(), state));
                }
                data.add(value.get());
            }
            boolean current = (code >> (bits.size() - 1 - bitIndex) & 1) == 1;
            Optional<Boolean> next = bit.kind().next(current, data);
            if (next.isEmpty()) {
                return refused(InferenceObstacle.of(Kind.FORBIDDEN_SET_AND_RESET, bit.name(), state));
            }
            nextCode = nextCode << 1 | Bit.number(next.get());
        }
        List<Boolean> outputs = new ArrayList<>();
        for (String outputName : outputNames) {
            Optional<Boolean> value = bitOf(values.get(column++));
            if (value.isEmpty()) {
                return refused(InferenceObstacle.of(Kind.UNDEFINED_OUTPUT, outputName, state));
            }
            outputs.add(value.get());
        }
        return new RowReading(Optional.of(new Step(nextCode, outputs)), Optional.empty());
    }

    private static RowReading refused(InferenceObstacle obstacle) {
        return new RowReading(Optional.empty(), Optional.of(obstacle));
    }

    /** A data pin as the flip-flop shows it: {@code D}, {@code J}. */
    private static String displayed(String pinName) {
        return pinName.toUpperCase(Locale.ROOT);
    }

    private static Optional<Boolean> bitOf(Value value) {
        return value.isFullyDefined() ? Optional.of(value.bits() != 0L) : Optional.empty();
    }
}
