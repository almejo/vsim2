package cl.almejo.vsim.ui.truthtable;

import cl.almejo.vsim.core.truthtable.TruthTable;

import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The truth table window's content as a user sees it once the table is computed (the hint to try a row and the
 * Karnaugh button shown, {@code currentRow} highlighted), for pictures painted in tests of other packages.
 */
public final class TruthTableContents {

    private TruthTableContents() {
    }

    /** The content showing {@code table} with {@code currentRow} highlighted; its buttons do nothing. */
    public static JComponent showing(TruthTable table, int currentRow) {
        TruthTablePanel panel = new TruthTablePanel(new NoControls(), () -> { }, () -> { });
        panel.showTable(table);
        panel.showCurrentRow(OptionalInt.of(currentRow));
        panel.allowTryingRows(true);
        panel.offerWizard(Optional.empty());
        // a table puts its header on its scroll pane when it is shown; a picture never shows it
        JTable grid = panel.grid();
        ((JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, grid))
                .setColumnHeaderView(grid.getTableHeader());
        return panel;
    }

    /** Controls that ignore every button. */
    static final class NoControls implements TruthTableDisplay.Controls {
        @Override public void recalculate() { }
        @Override public void cancel() { }
        @Override public void closed() { }
        @Override public void tryRow(int row) { }
    }
}
