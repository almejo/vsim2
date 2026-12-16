package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.logic.Bit;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.ComponentComparison;
import cl.almejo.vsim.core.machine.BusText;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * What the test table shows of a machine at one moment (hito 4, task 5): the tests (the machine's, or an unwritten
 * empty «Prueba 1» while it has none), the chosen one run on the machine, the rows made from its pins (in the shape of
 * the wave strip: inputs, «estado», then each output with what was expected of it, and the ✓/✗ row) and where each
 * cell is. Immutable; the table makes a new one after every change of the session.
 * <p>
 * Column k is the cycle before edge k: the state during it, the inputs given, and the outputs just before the edge
 * (decision 3). After the last column a dimmed ghost column says where the last edge leads.
 */
final class MachineTestTableModel {

    /** The width of a state code in the state row (64 states fit in 6 bits). */
    static final int STATE_CODE_WIDTH = 8;

    /** What a row shows. */
    enum Kind {
        GROUP, BUS, INPUT, RESET, STATE, OUTPUT, COMPARED, EXPECTED, VERDICT;

        /** Whether a click or a key changes its cells. */
        boolean editable() {
            return this == INPUT || this == RESET || this == EXPECTED;
        }
    }

    /** One row: its kind, its name, the pin it belongs to (by id) and where it is. */
    record Row(Kind kind, String label, Optional<String> pinId, int top, int height) {
    }

    private final StateMachine machine;
    private final List<MachineTest> tests;
    private final boolean unwritten;
    private final int testIndex;
    private final int chosenColumn;
    private final List<MachineTestRun.TestResult> results;
    private final Optional<ComponentComparison.Reading> comparison;
    /** The compared component's name, for the rows and tips that say what is compared; empty when not known. */
    private final Optional<String> comparedName;
    private final List<Row> rows;
    private final MachineTestLayout layout;

    private MachineTestTableModel(StateMachine machine, int chosenTest, int chosenColumn,
                                  List<MachineTestRun.TestResult> results,
                                  Optional<ComponentComparison.Reading> comparison, MachineTestLayout layout,
                                  Optional<String> comparedName) {
        this.machine = machine;
        this.comparedName = comparedName;
        this.layout = layout;
        this.comparison = comparison;
        this.unwritten = machine.tests().isEmpty();
        this.tests = shown(machine.tests());
        this.testIndex = clamp(chosenTest, tests.size());
        this.results = results;
        this.chosenColumn = clamp(chosenColumn, test().columns().size());
        this.rows = rowsOf(machine, layout, test().showsReset(), comparison.isPresent(), comparedName);
    }

    static MachineTestTableModel of(StateMachine machine, int chosenTest, int chosenColumn) {
        return of(machine, chosenTest, chosenColumn, Optional.empty());
    }

    /** As above, with what the component the chosen test compares with gave (its rows are shown). */
    static MachineTestTableModel of(StateMachine machine, int chosenTest, int chosenColumn,
                                    Optional<ComponentComparison.Reading> comparison) {
        return new MachineTestTableModel(machine, chosenTest, chosenColumn,
                MachineTestRun.runAll(machine.withTests(shown(machine.tests()))), comparison,
                MachineTestLayout.basic(), Optional.empty());
    }

    /**
     * As {@link #of}, reusing {@code previous}'s run when the machine is the same instance: choosing a test or a
     * column runs nothing again (a run of 16 tests × 64 columns costs milliseconds on the EDT).
     */
    static MachineTestTableModel of(StateMachine machine, int chosenTest, int chosenColumn,
                                    Optional<ComponentComparison.Reading> comparison,
                                    MachineTestTableModel previous) {
        if (previous.machine != machine) {
            MachineTestTableModel fresh = of(machine, chosenTest, chosenColumn, comparison).withLayout(previous.layout);
            return previous.comparedName.map(fresh::withComparedName).orElse(fresh);
        }
        return new MachineTestTableModel(machine, chosenTest, chosenColumn, previous.results, comparison,
                previous.layout, previous.comparedName);
    }

    /** The same table saying the compared component is called {@code name} (its row, its tips and the summary). */
    MachineTestTableModel withComparedName(String name) {
        Optional<String> named = Optional.of(name);
        return named.equals(comparedName) ? this
                : new MachineTestTableModel(machine, testIndex, chosenColumn, results, comparison, layout, named);
    }

    /** The same table with its pieces sized by {@code newLayout} (the grid's, from its font and the scale). */
    MachineTestTableModel withLayout(MachineTestLayout newLayout) {
        return newLayout.equals(layout) ? this
                : new MachineTestTableModel(machine, testIndex, chosenColumn, results, comparison, newLayout,
                comparedName);
    }

    MachineTestLayout layout() {
        return layout;
    }

    /**
     * The tests a table shows for {@code tests}: those, or one empty «Prueba 1» while there are none (decision 8: it is
     * written only when something in it changes).
     */
    static List<MachineTest> shown(List<MachineTest> tests) {
        if (!tests.isEmpty()) {
            return tests;
        }
        return List.of(MachineTest.empty(MachineTests.freeId(List.of()), defaultName(List.of()),
                MachineTests.DEFAULT_COLUMNS));
    }

    /** «Prueba n» for a new test: n one more than the tests there are, skipping a name already taken. */
    static String defaultName(List<MachineTest> tests) {
        for (int number = tests.size() + 1; ; number++) {
            String name = Messages.format("machine.test.defaultName", number);
            if (tests.stream().noneMatch(test -> test.name().equals(name))) {
                return name;
            }
        }
    }

    private static int clamp(int index, int size) {
        return Math.max(0, Math.min(index, size - 1));
    }

    private static List<Row> rowsOf(StateMachine machine, MachineTestLayout layout, boolean showsReset,
                                    boolean compared, Optional<String> comparedName) {
        List<Row> rows = new ArrayList<>();
        Consumer<Row> add = rows::add;
        if (!machine.inputs().isEmpty() || showsReset) {
            add.accept(new Row(Kind.GROUP, Messages.text("machine.test.row.inputs"), Optional.empty(), 0,
                    layout.groupHeight()));
            if (machine.inputsAsBus()) {
                add.accept(new Row(Kind.BUS, MachinePieceRows.inputsText(machine), Optional.empty(), 0,
                        layout.groupHeight()));
            }
            for (MachinePin pin : machine.inputs()) {
                add.accept(new Row(Kind.INPUT, pin.name(), Optional.of(pin.id()), 0, layout.rowHeight()));
            }
            if (showsReset) {
                add.accept(new Row(Kind.RESET, Messages.text("machine.test.row.reset"), Optional.empty(), 0,
                        layout.rowHeight()));
            }
        }
        add.accept(new Row(Kind.STATE, Messages.text("machine.test.row.state"), Optional.empty(), 0,
                layout.rowHeight()));
        if (!machine.outputs().isEmpty()) {
            add.accept(new Row(Kind.GROUP, Messages.text("machine.test.row.outputs"), Optional.empty(), 0,
                    layout.groupHeight()));
            if (machine.outputsAsBus()) {
                add.accept(new Row(Kind.BUS, MachinePieceRows.outputsText(machine), Optional.empty(), 0,
                        layout.groupHeight()));
            }
            for (MachinePin pin : machine.outputs()) {
                String outputLabel = compared ? Messages.format("machine.test.row.ofMachine", pin.name()) : pin.name();
                add.accept(new Row(Kind.OUTPUT, outputLabel, Optional.of(pin.id()), 0, layout.rowHeight()));
                if (compared) {
                    String comparedLabel = comparedName
                            .map(name -> Messages.format("machine.test.row.comparedOf", pin.name(), name))
                            .orElseGet(() -> Messages.format("machine.test.row.compared", pin.name()));
                    add.accept(new Row(Kind.COMPARED, comparedLabel,
                            Optional.of(pin.id()), 0, layout.rowHeight()));
                }
                add.accept(new Row(Kind.EXPECTED, Messages.format("machine.test.row.expected", pin.name()),
                        Optional.of(pin.id()), 0, layout.rowHeight()));
            }
        }
        add.accept(new Row(Kind.VERDICT, Messages.text("machine.test.row.verdict"), Optional.empty(), 0,
                layout.rowHeight()));
        List<Row> placed = new ArrayList<>();
        int top = 0;
        for (Row row : rows) {
            placed.add(new Row(row.kind(), row.label(), row.pinId(), top, row.height()));
            top += row.height();
        }
        return List.copyOf(placed);
    }

    StateMachine machine() {
        return machine;
    }

    /** The tests shown, one per tab. */
    List<MachineTest> tests() {
        return tests;
    }

    /** True while the machine has no test and the table shows the empty «Prueba 1» it has not written yet. */
    boolean unwritten() {
        return unwritten;
    }

    int testIndex() {
        return testIndex;
    }

    MachineTest test() {
        return tests.get(testIndex);
    }

    MachineTestRun.TestResult result() {
        return results.get(testIndex);
    }

    /** The shown test's run with what the compared component gave: the one place that counts a red column as ✗. */
    private MachineTestOutcomes.Outcome outcome() {
        return new MachineTestOutcomes.Outcome(result(), comparison);
    }

    int chosenColumn() {
        return chosenColumn;
    }

    List<Row> rows() {
        return rows;
    }

    int columnCount() {
        return test().columns().size();
    }

    /** The columns and the ghost column after them. */
    int width() {
        return columnCount() * layout.columnWidth() + layout.ghostWidth();
    }

    int height() {
        Row last = rows.getLast();
        return last.top() + last.height();
    }

    /** The cell of {@code row} in {@code column}; {@link #columnCount()} is the ghost column. */
    Rectangle cell(int row, int column) {
        Row found = rows.get(row);
        return new Rectangle(column * layout.columnWidth(), found.top(),
                column == columnCount() ? layout.ghostWidth() : layout.columnWidth(), found.height());
    }

    /** The real column under {@code x} (not the ghost). */
    OptionalInt columnAt(int x) {
        int column = Math.floorDiv(x, layout.columnWidth());
        return x >= 0 && column < columnCount() ? OptionalInt.of(column) : OptionalInt.empty();
    }

    /** The column under {@code x}, the ghost column ({@link #columnCount()}) included; -1 left of the table. */
    int columnOrGhostAt(int x) {
        return x < 0 ? -1 : x >= columnCount() * layout.columnWidth() ? columnCount()
                : Math.floorDiv(x, layout.columnWidth());
    }

    /** The row under {@code y}. */
    OptionalInt rowAt(int y) {
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            if (y >= row.top() && y < row.top() + row.height()) {
                return OptionalInt.of(index);
            }
        }
        return OptionalInt.empty();
    }

    boolean input(int column, String pinId) {
        return test().columns().get(column).input(pinId);
    }

    /** Whether the table has the rows of the component the chosen test compares with. */
    boolean comparing() {
        return comparison.isPresent();
    }

    /** What the compared component gave for the output {@code pinId} in {@code column}; empty without a value. */
    Optional<Boolean> compared(int column, String pinId) {
        return comparison.flatMap(reading -> reading.value(column, pinId));
    }

    /**
     * Whether the compared run went over its budget before {@code column} (a component that never rests, like one with
     * a clock inside): its «?» there is not a wrong value, the run had no time for it.
     */
    private boolean ranOutOfTime(int column) {
        return comparison.filter(reading -> reading.ranOutOfTime(column)).isPresent();
    }

    /** Whether the compared component gave other than the machine for the output {@code pinId} in {@code column}. */
    boolean comparedDiffers(int column, String pinId) {
        return outcome().differs(column, pinId);
    }

    /** The outputs where the compared component gave other than the machine in {@code column}, in pin order. */
    private List<String> comparedDifferences(int column) {
        return outcome().differences(column);
    }

    /**
     * The column's ✓ or ✗: the machine's against what is expected, and ✗ as well where the compared component is red
     * (it differs from the machine), so a test is never all ✓ with red cells. Empty past the columns that ran.
     */
    Optional<MachineTestRun.Verdict> verdict(int column) {
        return columnResult(column).map(result -> outcome().verdict(column));
    }

    boolean reset(int column) {
        return test().columns().get(column).reset();
    }

    LogicValue expected(int column, String pinId) {
        return test().columns().get(column).expected(pinId);
    }

    /** Whether the bus row {@code row} is the inputs' (it is above the state row) and not the outputs'. */
    boolean busIsInputs(int row) {
        return row < rows.stream().map(Row::kind).toList().indexOf(Kind.STATE);
    }

    /** The pin ids of the bus row {@code row}, lowest bit first (the machine's pin order). */
    List<String> busPinIds(int row) {
        List<MachinePin> pins = busIsInputs(row) ? machine.inputs() : machine.outputs();
        return pins.stream().map(MachinePin::id).toList();
    }

    /**
     * What the bus row {@code row} shows in {@code column}: the inputs' value in hex, or the value expected of the
     * outputs; «·» (no importa) when some output has nothing expected.
     */
    String busCellText(int row, int column) {
        List<String> pinIds = busPinIds(row);
        boolean inputs = busIsInputs(row);
        long value = 0;
        for (int bit = 0; bit < pinIds.size(); bit++) {
            String pinId = pinIds.get(bit);
            if (!inputs && expected(column, pinId) == LogicValue.DONT_CARE) {
                return "·";
            }
            boolean one = inputs ? input(column, pinId) : expected(column, pinId) == LogicValue.ONE;
            value |= one ? 1L << bit : 0;
        }
        return BusText.format(value, pinIds.size());
    }

    /** The run's column, when the test could run. */
    Optional<MachineTestRun.ColumnResult> columnResult(int column) {
        List<MachineTestRun.ColumnResult> columns = result().columns();
        return column < columns.size() ? Optional.of(columns.get(column)) : Optional.empty();
    }

    /** The index of a state in the machine (its code in the state row), or -1. */
    int stateIndex(String stateId) {
        List<MachineState> states = machine.states();
        for (int index = 0; index < states.size(); index++) {
            if (states.get(index).id().equals(stateId)) {
                return index;
            }
        }
        return -1;
    }

    String stateName(String stateId) {
        return machine.state(stateId).map(MachineState::name).orElse(stateId);
    }

    /** «→ S2»: where the last edge leads; none for a test that cannot run. */
    Optional<String> ghostText() {
        List<MachineTestRun.ColumnResult> columns = result().columns();
        if (columns.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(Messages.format("machine.test.ghost", stateName(columns.getLast().nextStateId())));
    }

    /** Whether {@code x} is over the «+» after the last column (the ghost column's slot of the header). */
    boolean plusAt(int x) {
        return x >= columnCount() * layout.columnWidth() && x < width();
    }

    boolean canAddColumn() {
        return columnCount() < MachineTests.MAXIMUM_COLUMNS;
    }

    boolean canDeleteColumn() {
        return columnCount() > 1;
    }

    boolean canAddTest() {
        return tests.size() < MachineTests.MAXIMUM_TESTS;
    }

    /** A tab's title: the test's name and ✓ or ✗ when it has a verdict (the shown test's red columns count). */
    String tabTitle(int index) {
        return tabTitle(index, Optional.empty());
    }

    /**
     * A tab's title as above; the tests that are not shown take their verdict from {@code outcomes} (every test's run
     * with its comparison, when it is known), else from the machine's own run.
     */
    String tabTitle(int index, Optional<List<MachineTestOutcomes.Outcome>> outcomes) {
        String name = tests.get(index).name();
        MachineTestRun.Verdict verdict = index == testIndex ? outcome().verdict()
                : outcomes.filter(known -> index < known.size()).map(known -> known.get(index).verdict())
                .orElseGet(() -> results.get(index).verdict());
        return switch (verdict) {
            case PASS -> Messages.format("machine.test.tab.passing", name);
            case FAIL -> Messages.format("machine.test.tab.failing", name);
            case NOTHING_EXPECTED -> name;
        };
    }

    /** «Prueba «Dos 1 seguidos»: 3 ✓, 1 ✗ · en el flanco 2 salió Z = 0». */
    String summary() {
        String name = test().name();
        MachineTestRun.TestResult result = result();
        if (result.stop().isPresent()) {
            return Messages.format("machine.test.summary.noInitial", name);
        }
        List<MachineTestRun.Verdict> verdicts = IntStream.range(0, result.columns().size())
                .mapToObj(column -> verdict(column).orElseThrow()).toList();
        long passing = verdicts.stream().filter(MachineTestRun.Verdict.PASS::equals).count();
        long failing = verdicts.stream().filter(MachineTestRun.Verdict.FAIL::equals).count();
        if (passing == 0 && failing == 0) {
            return Messages.format("machine.test.summary.nothingExpected", name);
        }
        String counts = Messages.format("machine.test.summary.counts", name, passing, failing);
        List<Integer> machineColumns = new ArrayList<>();
        List<Integer> comparedColumns = new ArrayList<>();
        for (int column = 0; column < result.columns().size(); column++) {
            if (firstMismatch(result.columns().get(column)).isPresent()) {
                machineColumns.add(column);
            } else if (!comparedDifferences(column).isEmpty()) {
                comparedColumns.add(column);
            }
        }
        if (!machineColumns.isEmpty() && !comparedColumns.isEmpty()) {
            return counts + bothCauses(result, machineColumns, comparedColumns);
        }
        if (!machineColumns.isEmpty()) {
            int column = machineColumns.getFirst();
            MachineTestRun.ColumnResult found = result.columns().get(column);
            return counts + Messages.format("machine.test.summary.failure", column + 1,
                    pinName(firstMismatch(found).orElseThrow()),
                    bit(found.outputs().get(firstMismatch(found).orElseThrow())));
        }
        if (!comparedColumns.isEmpty()) {
            int column = comparedColumns.getFirst();
            return counts + comparedFailure(column, comparedDifferences(column).getFirst());
        }
        return counts;
    }

    /** « · flanco 2: la máquina dio «Z» = 1 y esperabas 0 · flancos 3–8: el circuito da distinto que la máquina». */
    private String bothCauses(MachineTestRun.TestResult result, List<Integer> machineColumns,
                              List<Integer> comparedColumns) {
        MachineTestRun.ColumnResult found = result.columns().get(machineColumns.getFirst());
        String pinId = firstMismatch(found).orElseThrow();
        int gave = bit(found.outputs().get(pinId));
        return Messages.format("machine.test.summary.bothMachine", edges(machineColumns), pinName(pinId), gave,
                1 - gave) + Messages.format("machine.test.summary.bothCompared", edges(comparedColumns));
    }

    /** «flanco 2», «flancos 3–8» or «flancos 4–5, 8»: the columns as edge numbers, runs collapsed. */
    private static String edges(List<Integer> columns) {
        List<String> runs = new ArrayList<>();
        int start = 0;
        while (start < columns.size()) {
            int end = start;
            while (end + 1 < columns.size() && columns.get(end + 1) == columns.get(end) + 1) {
                end++;
            }
            runs.add(end == start ? String.valueOf(columns.get(start) + 1)
                    : (columns.get(start) + 1) + "–" + (columns.get(end) + 1));
            start = end + 1;
        }
        boolean several = columns.size() > 1;
        return Messages.format(several ? "machine.test.summary.edges" : "machine.test.summary.edge",
                String.join(", ", runs));
    }

    /** « · en el flanco 2 el circuito dio Z = 1», that it gave neither 0 nor 1, or that the run had no time for it. */
    private String comparedFailure(int column, String pinId) {
        if (ranOutOfTime(column)) {
            return Messages.format("machine.test.summary.comparedOutOfTime", column + 1);
        }
        return compared(column, pinId)
                .map(value -> Messages.format("machine.test.summary.comparedFailure", column + 1, pinName(pinId),
                        bit(value)))
                .orElseGet(() -> Messages.format("machine.test.summary.comparedNoValue", column + 1,
                        pinName(pinId)));
    }

    private static Optional<String> firstMismatch(MachineTestRun.ColumnResult column) {
        return column.matches().entrySet().stream().filter(entry -> !entry.getValue()).map(Map.Entry::getKey)
                .findFirst();
    }

    private String pinName(String pinId) {
        return machine.outputs().stream().filter(pin -> pin.id().equals(pinId)).map(MachinePin::name).findFirst()
                .orElse(pinId);
    }

    private static int bit(Boolean value) {
        return Bit.number(Boolean.TRUE.equals(value));
    }

    /** Whether the output {@code pinId} came out other than expected in {@code column}. */
    boolean mismatch(int column, String pinId) {
        return columnResult(column).map(result -> Boolean.FALSE.equals(result.matches().get(pinId))).orElse(false);
    }

    /** What the pointer over a cell is told: why a result is wrong, how to change a cell, a state's whole name. */
    Optional<String> tooltip(int row, int column) {
        Row found = rows.get(row);
        if (column == columnCount()) {
            return found.kind() == Kind.STATE && !result().columns().isEmpty()
                    ? Optional.of(Messages.format("machine.test.ghostTip",
                    stateName(result().columns().getLast().nextStateId())))
                    : Optional.empty();
        }
        if (column < 0 || column > columnCount()) {
            return Optional.empty();
        }
        return switch (found.kind()) {
            case INPUT -> Optional.of(Messages.text("machine.test.cell.inputTip"));
            case RESET -> Optional.of(Messages.text("machine.test.cell.resetTip"));
            case EXPECTED -> Optional.of(Messages.text("machine.test.cell.expectedTip"));
            case OUTPUT -> mismatch(column, found.pinId().orElseThrow())
                    ? Optional.of(mismatchText(column, found.pinId().get())) : Optional.empty();
            case STATE -> columnResult(column).map(result -> stateName(result.stateId()));
            case VERDICT -> verdictText(column);
            case COMPARED -> Optional.of(comparedText(column, found.pinId().orElseThrow()));
            case GROUP -> Optional.of(found.label());
            case BUS -> Optional.of(Messages.text("machine.test.cell.busTip"));
        };
    }

    /** Why a column is ✗: each output that came out other than expected, then each the compared circuit gave wrong. */
    private Optional<String> verdictText(int column) {
        if (verdict(column).filter(MachineTestRun.Verdict.FAIL::equals).isEmpty()) {
            return Optional.empty();
        }
        MachineTestRun.ColumnResult result = columnResult(column).orElseThrow();
        List<String> parts = new ArrayList<>();
        result.matches().entrySet().stream().filter(entry -> !entry.getValue())
                .map(entry -> Messages.format("machine.test.cell.mismatchNamed", pinName(entry.getKey()),
                        1 - bit(result.outputs().get(entry.getKey())), bit(result.outputs().get(entry.getKey()))))
                .forEach(parts::add);
        comparedDifferences(column).forEach(pinId -> parts.add(Messages.format("machine.test.cell.comparedNamed",
                pinName(pinId), comparedText(column, pinId))));
        return Optional.of(String.join(" · ", parts));
    }

    /** What the violet rows are: what the compared component gives with the same inputs, and what red means. */
    private String comparedTip() {
        return comparedName.map(name -> Messages.format("machine.test.cell.comparedTipNamed", name))
                .orElseGet(() -> Messages.text("machine.test.cell.comparedTip"));
    }

    /** What the pointer over the name of row {@code row} says besides the name: only the violet rows have one. */
    Optional<String> rowTooltip(int row) {
        return rows.get(row).kind() == Kind.COMPARED ? Optional.of(comparedTip()) : Optional.empty();
    }

    /** What the compared component gave, and when it is not what the machine gave, both. */
    private String comparedText(int column, String pinId) {
        if (!comparedDiffers(column, pinId)) {
            return comparedTip();
        }
        if (ranOutOfTime(column)) {
            return Messages.text("machine.test.cell.comparedOutOfTime");
        }
        int machineValue = bit(columnResult(column).orElseThrow().outputs().get(pinId));
        return compared(column, pinId)
                .map(value -> Messages.format("machine.test.cell.comparedDiffers", bit(value), machineValue))
                .orElseGet(() -> Messages.format("machine.test.cell.comparedNoValue", machineValue));
    }

    private String mismatchText(int column, String pinId) {
        int came = bit(columnResult(column).orElseThrow().outputs().get(pinId));
        return Messages.format("machine.test.cell.mismatch", 1 - came, came);
    }
}
