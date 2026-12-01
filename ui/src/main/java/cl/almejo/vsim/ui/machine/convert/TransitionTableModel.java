package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.core.machine.convert.TransitionRow;
import cl.almejo.vsim.core.machine.convert.TransitionTable;
import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Step 3's table: per row the state, its code bit by bit, the inputs, the next state and its code ({@code Q1⁺}), with
 * JK or T the excitation of every flip-flop, and the outputs. A code no state has reads «no se usa» and X («no
 * importa») after its inputs.
 */
final class TransitionTableModel extends AbstractTableModel {

    private static final String NEXT_MARK = "⁺";
    private static final String DONT_CARE = "X";
    private static final String NOTHING = "—";
    private static final int GROUP_STATE = 0;
    private static final int GROUP_INPUTS = 1;
    private static final int GROUP_NEXT = 2;

    private final transient StateMachine machine;
    private final transient TransitionTable table;
    private final List<String> columns = new ArrayList<>();
    private final List<Integer> groups = new ArrayList<>();
    private final List<Integer> bands = new ArrayList<>();
    private final List<Integer> nameColumns = new ArrayList<>();

    TransitionTableModel(StateMachine machine, TransitionTable table) {
        this.machine = machine;
        this.table = table;
        nameColumns.add(columns.size());
        add(Messages.text("machine.convert.table.state"), GROUP_STATE);
        table.codes().bitNames().forEach(bit -> add(bit, GROUP_STATE));
        table.inputBitNames().forEach(name -> add(name, GROUP_INPUTS));
        nameColumns.add(columns.size());
        add(Messages.text("machine.convert.table.next"), GROUP_NEXT);
        table.codes().bitNames().forEach(bit -> add(bit + NEXT_MARK, GROUP_NEXT));
        int outputGroup = GROUP_NEXT + 1;
        if (showsExcitation()) {
            table.excitationNames().forEach(name -> add(name, GROUP_NEXT + 1));
            outputGroup++;
        }
        int lastGroup = outputGroup;
        table.outputBitNames().forEach(name -> add(name, lastGroup));
        Optional<String> previous = Optional.of("");
        int band = -1;
        for (TransitionRow row : table.rows()) {
            if (band < 0 || !previous.equals(row.stateId())) {
                band++;
            }
            previous = row.stateId();
            bands.add(band % 2);
        }
    }

    private void add(String name, int group) {
        columns.add(name);
        groups.add(group);
    }

    /** The shade (0 or 1) of {@code row}: rows of one state share it, the next state takes the other. */
    int bandOf(int row) {
        return bands.get(row);
    }

    /** The group of {@code column}: state and code, inputs, next state and code, excitation, outputs. */
    int groupOf(int column) {
        return groups.get(column);
    }

    /** Whether {@code column} lists state names, the ones that need room. */
    boolean isStateName(int column) {
        return nameColumns.contains(column);
    }

    /** With D the excitation is the next code, already shown. */
    private boolean showsExcitation() {
        return table.flipFlops() != FlipFlopKind.D;
    }

    @Override
    public int getRowCount() {
        return table.rows().size();
    }

    @Override
    public int getColumnCount() {
        return columns.size();
    }

    @Override
    public String getColumnName(int column) {
        return columns.get(column);
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        return cells(table.rows().get(rowIndex)).get(columnIndex);
    }

    /** Every cell of {@code row}, in column order. */
    List<String> cells(TransitionRow row) {
        List<String> cells = new ArrayList<>();
        int bits = table.codes().bitCount();
        cells.add(row.stateId().map(id -> ConversionTexts.stateName(machine, id))
                .orElseGet(() -> Messages.text("machine.convert.table.unused")));
        row.code().chars().forEach(bit -> cells.add(String.valueOf((char) bit)));
        row.inputs().chars().forEach(bit -> cells.add(String.valueOf((char) bit)));
        cells.add(row.nextStateId().map(id -> ConversionTexts.stateName(machine, id)).orElse(NOTHING));
        String next = row.nextCode().orElse(DONT_CARE.repeat(bits));
        next.chars().forEach(bit -> cells.add(String.valueOf((char) bit)));
        if (showsExcitation()) {
            row.excitation().forEach(value -> cells.add(text(value)));
        }
        row.outputs().forEach(value -> cells.add(text(value)));
        return cells;
    }

    private static String text(LogicValue value) {
        return switch (value) {
            case ZERO -> "0";
            case ONE -> "1";
            case DONT_CARE -> DONT_CARE;
        };
    }
}
