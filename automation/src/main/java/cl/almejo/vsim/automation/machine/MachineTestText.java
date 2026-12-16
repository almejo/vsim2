package cl.almejo.vsim.automation.machine;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachinePinEdits;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.TestColumn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A machine's test as the AI writes and reads it: one string per pin, by pin name, one character per column (the
 * circuit file's way, by name instead of pin id): {@code 0}/{@code 1} for an input and for {@code RST},
 * {@code 0}/{@code 1}/{@code -} («no importa») for an expected output. {@code x: "10101101"}.
 */
public final class MachineTestText {

    private static final char ZERO = '0';
    private static final char ONE = '1';
    private static final char DONT_CARE = '-';

    private MachineTestText() {
    }

    /**
     * The columns {@code inputs}, {@code expected} and {@code reset} describe for {@code machine}: an input left out
     * is 0, an output left out expects nothing.
     *
     * @throws AutomationException INVALID_PARAMETER for a name that is not a pin of its side, a character that is not
     *                             allowed, strings of different lengths, or no string or more than
     *                             {@link MachineTests#MAXIMUM_COLUMNS} columns
     */
    public static List<TestColumn> columns(StateMachine machine, Map<String, String> inputs,
                                           Map<String, String> expected, Optional<String> reset) {
        int count = columnCount(inputs, expected, reset);
        List<TestColumn> columns = new ArrayList<>(Collections.nCopies(count, TestColumn.EMPTY));
        inputs.forEach((name, values) -> putInputs(columns, pinId(machine, MachinePinEdits.Side.INPUT, name),
                name, values));
        expected.forEach((name, values) -> putExpected(columns, pinId(machine, MachinePinEdits.Side.OUTPUT, name),
                name, values));
        reset.ifPresent(values -> putResets(columns, values));
        return List.copyOf(columns);
    }

    private static void putInputs(List<TestColumn> columns, String pinId, String name, String values) {
        for (int column = 0; column < columns.size(); column++) {
            columns.set(column, columns.get(column).withInput(pinId, cell(name, values, column, false) == ONE));
        }
    }

    private static void putExpected(List<TestColumn> columns, String pinId, String name, String values) {
        for (int column = 0; column < columns.size(); column++) {
            columns.set(column, columns.get(column).withExpected(pinId,
                    expectedValue(cell(name, values, column, true))));
        }
    }

    private static void putResets(List<TestColumn> columns, String values) {
        for (int column = 0; column < columns.size(); column++) {
            columns.set(column, columns.get(column).withReset(cell("RST", values, column, false) == ONE));
        }
    }

    /** The inputs of {@code test} by input pin name, every input pin of {@code machine} in pin order. */
    public static Map<String, String> inputs(StateMachine machine, MachineTest test) {
        Map<String, String> byName = new LinkedHashMap<>();
        for (MachinePin pin : machine.inputs()) {
            StringBuilder text = new StringBuilder();
            test.columns().forEach(column -> text.append(column.input(pin.id()) ? ONE : ZERO));
            byName.put(pin.name(), text.toString());
        }
        return byName;
    }

    /**
     * What {@code test} expects of each output pin of {@code machine}, by name; pins it expects nothing of left out.
     */
    public static Map<String, String> expected(StateMachine machine, MachineTest test) {
        Map<String, String> byName = new LinkedHashMap<>();
        for (MachinePin pin : machine.outputs()) {
            StringBuilder text = new StringBuilder();
            test.columns().forEach(column -> text.append(character(column.expected(pin.id()))));
            if (text.chars().anyMatch(character -> character != DONT_CARE)) {
                byName.put(pin.name(), text.toString());
            }
        }
        return byName;
    }

    /** The {@code RST} row of {@code test}; empty when no column resets. */
    public static Optional<String> reset(MachineTest test) {
        if (test.columns().stream().noneMatch(TestColumn::reset)) {
            return Optional.empty();
        }
        StringBuilder text = new StringBuilder();
        test.columns().forEach(column -> text.append(column.reset() ? ONE : ZERO));
        return Optional.of(text.toString());
    }

    /** One value per column: {@code 1} or {@code 0}. */
    public static String bits(List<Boolean> values) {
        StringBuilder text = new StringBuilder();
        values.forEach(value -> text.append(value ? ONE : ZERO));
        return text.toString();
    }

    private static int columnCount(Map<String, String> inputs, Map<String, String> expected,
                                   Optional<String> reset) {
        List<String> all = new ArrayList<>(inputs.values());
        all.addAll(expected.values());
        reset.ifPresent(all::add);
        if (all.isEmpty()) {
            throw invalid("A test needs at least one row of values (inputs, expected or reset)");
        }
        int count = all.getFirst().length();
        if (count == 0 || count > MachineTests.MAXIMUM_COLUMNS) {
            throw invalid("A test has 1 to " + MachineTests.MAXIMUM_COLUMNS + " columns (one character each)");
        }
        if (all.stream().anyMatch(values -> values.length() != count)) {
            throw invalid("Every row of a test needs the same number of characters (" + count + ")");
        }
        return count;
    }

    private static String pinId(StateMachine machine, MachinePinEdits.Side side, String name) {
        return machine.pin(side, name).map(MachinePin::id).orElseThrow(() -> invalid(name + " is not an "
                + (side == MachinePinEdits.Side.INPUT ? "input" : "output") + " of the machine; its "
                + (side == MachinePinEdits.Side.INPUT ? "inputs are " + machine.inputNames()
                : "outputs are " + machine.outputNames())
                + " (a name becomes a pin when a condition reads it or a state or arrow gives it a value)"));
    }

    private static char cell(String name, String values, int column, boolean dontCareAllowed) {
        char cell = values.charAt(column);
        if (cell == ZERO || cell == ONE || dontCareAllowed && cell == DONT_CARE) {
            return cell;
        }
        throw invalid("The values of " + name + " take only " + (dontCareAllowed ? "0, 1 and -" : "0 and 1")
                + "; column " + column + " has " + cell);
    }

    private static LogicValue expectedValue(char cell) {
        return switch (cell) {
            case ONE -> LogicValue.ONE;
            case ZERO -> LogicValue.ZERO;
            default -> LogicValue.DONT_CARE;
        };
    }

    private static char character(LogicValue value) {
        return switch (value) {
            case ONE -> ONE;
            case ZERO -> ZERO;
            case DONT_CARE -> DONT_CARE;
        };
    }

    private static AutomationException invalid(String message) {
        return new AutomationException(AutomationError.INVALID_PARAMETER, message);
    }
}
