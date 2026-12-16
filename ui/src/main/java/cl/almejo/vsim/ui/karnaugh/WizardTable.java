package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.FixedKeys;
import cl.almejo.vsim.ui.shortcuts.StandardKeys;

import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * The truth table of the wizard: row number, inputs, outputs. Step 1 edits it (a click on an output cycles
 * 0 → 1 → X; keys 0, 1, X set the selected output cell and space cycles it); step 2 shows it read-only. Both light the
 * row under the mouse and the row the map points at, through {@link HoverState}.
 */
final class WizardTable extends JTable {

    private static final int ROW_COLUMN_WIDTH = 44;
    private static final int VALUE_COLUMN_WIDTH = 48;

    private final KarnaughModel model;
    private final HoverState hover;
    private final TableModel tableModel;
    private int shownInputs;
    private int shownOutputs;
    /** Whether clicks and keys change the output cells (step 1, unless the table comes from expressions). */
    private boolean editsCells;
    private final List<KeyStroke> boundKeys = new ArrayList<>();

    WizardTable(KarnaughModel model, HoverState hover, boolean editable) {
        this.model = model;
        this.editsCells = editable;
        this.hover = hover;
        this.tableModel = new TableModel();
        this.shownInputs = model.inputCount();
        this.shownOutputs = model.outputCount();
        setModel(tableModel);
        setAutoResizeMode(AUTO_RESIZE_OFF);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setCellSelectionEnabled(editable);
        setRowSelectionAllowed(editable);
        setFocusable(editable);
        getTableHeader().setReorderingAllowed(false);
        getTableHeader().setResizingAllowed(false);
        setDefaultRenderer(Object.class, new Renderer());
        sizeColumns();
        model.addListener(this::modelChanged);
        hover.addListener(this::repaint);
        MouseAdapter mouse = new TableMouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        if (editable) {
            bindEditingKeys();
        }
    }

    /** The pointer: hovering lights the row in the maps, a left click changes the cell it is on. */
    private final class TableMouse extends MouseAdapter {
        @Override
        public void mouseMoved(MouseEvent event) {
            hover.setRow(rowAtPoint(event.getPoint()));
        }

        @Override
        public void mouseExited(MouseEvent event) {
            hover.setRow(-1);
        }

        @Override
        public void mousePressed(MouseEvent event) {
            if (editsCells && event.getButton() == MouseEvent.BUTTON1) {
                int row = rowAtPoint(event.getPoint());
                int output = outputOf(columnAtPoint(event.getPoint()));
                if (row >= 0 && output >= 0) {
                    model.cycle(output, row);
                }
            }
        }
    }

    /** 0, 1, X and Space write the cell under the cursor. */
    private void bindEditingKeys() {
        bindKey("karnaugh.zero", (output, row) -> model.setValue(output, row, LogicValue.ZERO),
                StandardKeys.ZERO, StandardKeys.ZERO_ON_KEYPAD);
        bindKey("karnaugh.one", (output, row) -> model.setValue(output, row, LogicValue.ONE),
                StandardKeys.ONE, StandardKeys.ONE_ON_KEYPAD);
        bindKey("karnaugh.dontCare", (output, row) -> model.setValue(output, row, LogicValue.DONT_CARE),
                FixedKeys.KARNAUGH_DONT_CARE);
        bindKey("karnaugh.cycle", model::cycle, StandardKeys.SPACE);
        // Shift+X (an upper-case X) writes X too.
        KeyStroke shiftX = FixedKeys.KARNAUGH_DONT_CARE_UPPER_CASE;
        getInputMap(JComponent.WHEN_FOCUSED).put(shiftX, "karnaugh.dontCare");
        boundKeys.add(shiftX);
    }

    /** Off for good: the table only shows the values (the table of «Circuito desde expresiones» in the wizard). */
    void stopEditing() {
        editsCells = false;
        setCellSelectionEnabled(false);
        setRowSelectionAllowed(false);
        setFocusable(false);
        boundKeys.forEach(stroke -> getInputMap(JComponent.WHEN_FOCUSED).remove(stroke));
        boundKeys.clear();
    }

    /** Which output a view column shows, or -1 for the row number and the inputs. */
    int outputOf(int column) {
        int output = column - 1 - model.inputCount();
        return column >= 0 && output >= 0 && output < model.outputCount() ? output : -1;
    }

    private interface CellEdit {
        void apply(int output, int row);
    }

    private void bindKey(String name, CellEdit edit, KeyStroke... strokes) {
        for (KeyStroke stroke : strokes) {
            getInputMap(JComponent.WHEN_FOCUSED).put(stroke, name);
            boundKeys.add(stroke);
        }
        getActionMap().put(name, Actions.unnamed(() -> editSelectedCell(edit)));
    }

    private void editSelectedCell(CellEdit edit) {
        int row = getSelectedRow();
        int output = outputOf(getSelectedColumn());
        if (row >= 0 && output >= 0) {
            edit.apply(output, row);
        }
    }

    /** A new shape rebuilds the columns; values and names keep the selection (for keyboard editing). */
    private void modelChanged() {
        if (model.inputCount() != shownInputs || model.outputCount() != shownOutputs) {
            shownInputs = model.inputCount();
            shownOutputs = model.outputCount();
            tableModel.fireTableStructureChanged();
            sizeColumns();
            return;
        }
        for (int column = 0; column < getColumnModel().getColumnCount(); column++) {
            getColumnModel().getColumn(column).setHeaderValue(tableModel.getColumnName(column));
        }
        getTableHeader().repaint();
        if (tableModel.getRowCount() > 0) {
            tableModel.fireTableRowsUpdated(0, tableModel.getRowCount() - 1);
        }
    }

    private void sizeColumns() {
        for (int column = 0; column < getColumnModel().getColumnCount(); column++) {
            int width = column == 0 ? ROW_COLUMN_WIDTH : VALUE_COLUMN_WIDTH;
            getColumnModel().getColumn(column).setPreferredWidth(width);
            getColumnModel().getColumn(column).setMinWidth(width);
        }
    }

    private final class TableModel extends AbstractTableModel {
        @Override
        public int getRowCount() {
            return model.rowCount();
        }

        @Override
        public int getColumnCount() {
            return 1 + model.inputCount() + model.outputCount();
        }

        @Override
        public String getColumnName(int column) {
            if (column == 0) {
                return Messages.text("karnaugh.table.row");
            }
            if (column <= model.inputCount()) {
                return model.inputNames().get(column - 1);
            }
            return model.outputNames().get(column - 1 - model.inputCount());
        }

        @Override
        public Object getValueAt(int row, int column) {
            if (column == 0) {
                return String.valueOf(row);
            }
            int inputCount = model.inputCount();
            if (column <= inputCount) {
                return (row >> (inputCount - column) & 1) == 1 ? "1" : "0";
            }
            return KarnaughMapView.valueText(model.value(column - 1 - inputCount, row));
        }
    }

    /** Centred values; outputs in bold, the row number muted, the hovered row lit. Colours read at paint time. */
    private final class Renderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value, selected, focused, row, column);
            setHorizontalAlignment(SwingConstants.CENTER);
            boolean output = outputOf(column) >= 0;
            setFont(table.getFont().deriveFont(output ? Font.BOLD : Font.PLAIN));
            if (!selected) {
                setForeground(column == 0 ? WizardColors.muted() : WizardColors.foreground());
                setBackground(row == hover.row()
                        ? WizardColors.blend(WizardColors.highlight(), table.getBackground(), 0.3)
                        : table.getBackground());
            }
            return this;
        }
    }
}
