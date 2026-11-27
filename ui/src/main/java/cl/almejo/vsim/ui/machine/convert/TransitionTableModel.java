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

/**
 * Step 3's table: per row the state, its code bit by bit, the inputs, the next state and its code ({@code Q1⁺}), with
 * JK or T the excitation of every flip-flop, and the outputs. A code no state has reads «no se usa» and X («no
 * importa») after its inputs.
 */
final class TransitionTableModel extends AbstractTableModel {

    private static final String NEXT_MARK = "⁺";
    private static final String DONT_CARE = "X";
    private static final String NOTHING = "—";

    private final transient StateMachine machine;
    private final transient TransitionTable table;
    private final List<String> columns = new ArrayList<>();

    TransitionTableModel(StateMachine machine, TransitionTable table) {
        this.machine = machine;
        this.table = table;
        columns.add(Messages.text("machine.convert.table.state"));
        columns.addAll(table.codes().bitNames());
        columns.addAll(table.inputBitNames());
        columns.add(Messages.text("machine.convert.table.next"));
        table.codes().bitNames().forEach(bit -> columns.add(bit + NEXT_MARK));
        if (showsExcitation()) {
            columns.addAll(table.excitationNames());
        }
        columns.addAll(table.outputBitNames());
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
