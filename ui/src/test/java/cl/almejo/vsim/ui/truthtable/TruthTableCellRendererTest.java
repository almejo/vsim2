package cl.almejo.vsim.ui.truthtable;

import cl.almejo.vsim.core.truthtable.Column;
import cl.almejo.vsim.core.truthtable.Row;
import cl.almejo.vsim.core.truthtable.TruthTable;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import java.awt.Color;
import java.awt.Component;
import java.util.List;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

class TruthTableCellRendererTest {

    private static final Color TEXT = Color.BLACK;
    private static final Color SELECTION_TEXT = Color.WHITE;

    private final TruthTable table = new TruthTable(
            List.of(new Column("A", "c1", 1)),
            List.of(new Column("Y", "c2", 1)),
            List.of(new Row(List.of(Value.ZERO), List.of(Value.ZERO), true),
                    new Row(List.of(Value.ONE), List.of(Value.ONE), true)),
            false);
    private final TruthTableModel model = new TruthTableModel(table);

    @Test
    void aRowPaintedAfterTheCurrentRowKeepsTheTablesTextColor() {
        JTable grid = new JTable(model);
        grid.setForeground(TEXT);
        grid.setSelectionForeground(SELECTION_TEXT);
        model.setCurrentRow(OptionalInt.of(1));
        TruthTableWindow.CellRenderer renderer = new TruthTableWindow.CellRenderer();

        Component current = renderer.getTableCellRendererComponent(grid, "1", false, false, 1, 0);
        assertThat(current.getForeground()).isEqualTo(SELECTION_TEXT);
        Component next = renderer.getTableCellRendererComponent(grid, "0", false, false, 0, 0);

        assertThat(next.getForeground())
                .as("the shared renderer must not keep the current row's color (white on white in the light theme)")
                .isEqualTo(TEXT);
    }
}
