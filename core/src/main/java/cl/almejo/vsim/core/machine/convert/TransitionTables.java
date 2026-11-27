package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.core.machine.MachineEvaluator;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Builds the {@link TransitionTable} of a coded machine. */
final class TransitionTables {

    private final StateMachine machine;
    private final StateCodes codes;
    private final FlipFlopKind flipFlops;
    private final MachineEvaluator evaluator;
    private final List<ConversionColumns.PinBit> inputBits;
    private final List<ConversionColumns.PinBit> outputBits;
    private final Map<String, String> stateByCode = new HashMap<>();

    private TransitionTables(StateMachine machine, StateCodes codes, FlipFlopKind flipFlops) {
        this.machine = machine;
        this.codes = codes;
        this.flipFlops = flipFlops;
        this.evaluator = MachineEvaluator.of(machine);
        this.inputBits = ConversionColumns.inputBits(machine);
        this.outputBits = ConversionColumns.outputBits(machine);
        codes.codeByStateId().forEach((stateId, code) -> stateByCode.put(code, stateId));
    }

    static TransitionTable table(StateMachine machine, StateCodes codes, FlipFlopKind flipFlops) {
        return new TransitionTables(machine, codes, flipFlops).build();
    }

    private TransitionTable build() {
        Set<String> taken = ConversionColumns.takenNames(machine);
        ConversionColumns.unique(codes.bitNames(), taken);
        List<String> excitationNames = ConversionColumns.excitationNames(flipFlops, codes.bitNames(), taken);
        List<String> listedCodes = listedCodes();
        long rowCount = (long) listedCodes.size() << inputBits.size();
        List<TransitionRow> rows = new ArrayList<>();
        if (rowCount <= TransitionTable.MAXIMUM_LISTED_ROWS) {
            for (String code : listedCodes) {
                for (int inputs = 0; inputs < 1 << inputBits.size(); inputs++) {
                    rows.add(row(code, inputs));
                }
            }
        }
        List<String> outputColumns = outputBits.stream().map(ConversionColumns.PinBit::column).toList();
        return new TransitionTable(flipFlops, codes, inputBits.stream().map(ConversionColumns.PinBit::column).toList(),
                excitationNames, outputColumns, rowCount, rows, spec(excitationNames, outputColumns));
    }

    /** Binary and Gray: every code, in numeric order; one flip-flop per state: the states' codes, in state order. */
    private List<String> listedCodes() {
        if (codes.encoding() == StateEncoding.ONE_HOT) {
            return List.copyOf(codes.codeByStateId().values());
        }
        List<String> all = new ArrayList<>();
        for (int value = 0; value < 1 << codes.bitCount(); value++) {
            all.add(StateCoding.binary(value, codes.bitCount()));
        }
        return all;
    }

    private TransitionRow row(String code, int inputs) {
        String inputText = StateCoding.binary(inputs, inputBits.size());
        String stateId = stateByCode.get(code);
        if (stateId == null) {
            List<LogicValue> unknownExcitation = Collections.nCopies(codes.bitCount()
                    * flipFlops.excitationPrefixes().size(), LogicValue.DONT_CARE);
            return new TransitionRow(Optional.empty(), code, inputText, Optional.empty(), Optional.empty(),
                    Optional.empty(), unknownExcitation, Collections.nCopies(outputBits.size(),
                    LogicValue.DONT_CARE));
        }
        MachineEvaluator.MachineStep step = evaluator.next(stateId, inputValues(inputs)).orElseThrow();
        String nextCode = codes.codeOf(step.nextStateId());
        return new TransitionRow(Optional.of(stateId), code, inputText, step.transitionId(),
                Optional.of(step.nextStateId()), Optional.of(nextCode), excitation(code, nextCode),
                outputs(step.outputs()));
    }

    /** The inputs by the machine's names, from the input bits {@code inputs} (the first bit the most significant). */
    Map<String, Boolean> inputValues(long inputs) {
        Map<String, Boolean> values = new LinkedHashMap<>();
        for (int index = 0; index < inputBits.size(); index++) {
            values.put(inputBits.get(index).name(), (inputs >> (inputBits.size() - 1 - index) & 1) == 1);
        }
        return values;
    }

    private List<LogicValue> excitation(String code, String nextCode) {
        List<LogicValue> values = new ArrayList<>();
        for (int bit = 0; bit < code.length(); bit++) {
            values.addAll(excitation(flipFlops, code.charAt(bit) == '1', nextCode.charAt(bit) == '1'));
        }
        return values;
    }

    /** What a flip-flop's inputs must be for it to go from {@code now} to {@code next}, in pin order. */
    static List<LogicValue> excitation(FlipFlopKind kind, boolean now, boolean next) {
        return switch (kind) {
            case D -> List.of(value(next));
            case JK -> now ? List.of(LogicValue.DONT_CARE, value(!next)) : List.of(value(next), LogicValue.DONT_CARE);
            case T -> List.of(value(now != next));
        };
    }

    private List<LogicValue> outputs(Map<String, Boolean> values) {
        return outputBits.stream().map(bit -> value(values.getOrDefault(bit.name(), false))).toList();
    }

    private static LogicValue value(boolean bit) {
        return bit ? LogicValue.ONE : LogicValue.ZERO;
    }

    /** The table as a truth table, when it fits one: state bits then input bits in, excitation then outputs out. */
    private Optional<TruthTableSpec> spec(List<String> excitationNames, List<String> outputColumns) {
        int variables = codes.bitCount() + inputBits.size();
        int columns = excitationNames.size() + outputColumns.size();
        if (variables > TruthTableSpec.MAXIMUM_INPUTS || columns > TruthTableSpec.MAXIMUM_OUTPUTS) {
            return Optional.empty();
        }
        List<List<LogicValue>> values = new ArrayList<>();
        for (int column = 0; column < columns; column++) {
            values.add(new ArrayList<>());
        }
        for (int code = 0; code < 1 << codes.bitCount(); code++) {
            for (int inputs = 0; inputs < 1 << inputBits.size(); inputs++) {
                TransitionRow row = row(StateCoding.binary(code, codes.bitCount()), inputs);
                List<LogicValue> cells = new ArrayList<>(row.excitation());
                cells.addAll(row.outputs());
                for (int column = 0; column < columns; column++) {
                    values.get(column).add(cells.get(column));
                }
            }
        }
        List<String> inputNames = new ArrayList<>(codes.bitNames());
        inputBits.forEach(bit -> inputNames.add(bit.column()));
        List<String> outputNames = new ArrayList<>(excitationNames);
        outputNames.addAll(outputColumns);
        return Optional.of(new TruthTableSpec("", inputNames, outputNames, values));
    }
}
