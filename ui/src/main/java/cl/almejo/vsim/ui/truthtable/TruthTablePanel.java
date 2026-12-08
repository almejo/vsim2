package cl.almejo.vsim.ui.truthtable;

import cl.almejo.vsim.core.truthtable.TruthTable;
import cl.almejo.vsim.core.truthtable.TruthTableText;
import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The content of the «Tabla de verdad — …» window (spec §5.1): feedback banner, summary, progress with «Cancelar», the
 * table (monospaced, a thicker line before the outputs, unsettled rows tinted with a tooltip), the hint to try a row
 * and «Copiar», «Exportar CSV…», «Abrir en el asistente de Karnaugh», «Recalcular», «Cerrar». Apart from its
 * {@link TruthTableWindow} so it can be built without a window (the tutorial paints it into a picture).
 */
final class TruthTablePanel extends JPanel {

    /** The warning; its color is read from the look and feel at each paint, so a theme change applies at once. */
    private final JLabel banner = new JLabel(TruthTableMessages.feedbackBanner()) {
        @Override
        public Color getForeground() {
            Color warning = UIManager.getColor("Component.warning.focusedBorderColor");
            return warning != null ? warning : UIManager.getColor("Label.foreground");
        }
    };
    private final JLabel summary = new JLabel(" ");
    private final JLabel status = new JLabel(" ");
    private final JLabel tryHint = new JLabel(TruthTableMessages.tryHint());
    private final JButton cancel = new JButton(Messages.text("truthTable.cancel"));
    private final JTable grid = new JTable();
    private final JButton copy = new JButton(Messages.text("truthTable.copy"));
    private final JButton export = new JButton(Messages.text("truthTable.exportCsv"));
    private final JButton wizard = new JButton(Messages.text("truthTable.openInWizard"));
    private final JButton close = new JButton(Messages.text("truthTable.close"));
    private TruthTable shown;
    private boolean tryingAllowed;

    /**
     * The content whose buttons ask {@code controls}, run {@code exportTable} («Exportar CSV…», which needs the window
     * for its chooser) and {@code closeWindow} («Cerrar»).
     */
    TruthTablePanel(TruthTableDisplay.Controls controls, Runnable exportTable, Runnable closeWindow) {
        super(new MigLayout("insets dialog, fill, wrap 1", "[grow, fill]", "[][][][grow, fill][][]"));
        banner.setVisible(false);
        add(banner, "hidemode 3");
        add(summary);
        add(progressRow(controls));
        prepareGrid(controls);
        add(new JScrollPane(grid), "width 240:420:, height 160:360:");
        tryHint.setVisible(false);
        add(tryHint, "hidemode 3");
        add(buttonRow(controls, exportTable, closeWindow));
    }

    /** The status of a computation and its «Cancelar», hidden until one runs. */
    private JPanel progressRow(TruthTableDisplay.Controls controls) {
        JPanel progress = new JPanel(new MigLayout("insets 0", "[grow, fill][]"));
        progress.add(status);
        progress.add(cancel);
        cancel.setVisible(false);
        cancel.addActionListener(event -> controls.cancel());
        return progress;
    }

    /** The table: monospaced, its columns fixed, and a double click on a row tries it when trying is allowed. */
    private void prepareGrid(TruthTableDisplay.Controls controls) {
        grid.setFont(new Font(Font.MONOSPACED, Font.PLAIN, grid.getFont().getSize()));
        grid.setDefaultRenderer(String.class, new CellRenderer());
        grid.getTableHeader().setReorderingAllowed(false);
        grid.setFillsViewportHeight(true);
        grid.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                int row = grid.rowAtPoint(event.getPoint());
                if (tryingAllowed && event.getClickCount() == 2 && row >= 0) {
                    controls.tryRow(grid.convertRowIndexToModel(row));
                }
            }
        });
    }

    /** Copiar, Exportar and the wizard on the left; Recalcular and Cerrar on the right. */
    private JPanel buttonRow(TruthTableDisplay.Controls controls, Runnable exportTable, Runnable closeWindow) {
        JPanel buttons = new JPanel(new MigLayout("insets 0", "[][][]push[][]"));
        JButton recalculate = new JButton(Messages.text("truthTable.recalculate"));
        buttons.add(copy);
        buttons.add(export);
        buttons.add(wizard, "hidemode 3");
        buttons.add(recalculate);
        buttons.add(close);
        copy.setEnabled(false);
        export.setEnabled(false);
        copy.addActionListener(event -> copyTable());
        export.addActionListener(event -> exportTable.run());
        wizard.setVisible(false);
        wizard.addActionListener(event -> controls.openInWizard());
        recalculate.addActionListener(event -> controls.recalculate());
        close.addActionListener(event -> closeWindow.run());
        return buttons;
    }

    /** «Cerrar»: the window's default button. */
    JButton closeButton() {
        return close;
    }

    JTable grid() {
        return grid;
    }

    /** The table shown last; null before the first one. */
    TruthTable shown() {
        return shown;
    }

    /** «Calculando… 37 %» with «Cancelar». */
    void showProgress(int percent) {
        status.setText(Messages.format("truthTable.progress", percent));
        cancel.setVisible(percent < 100);
    }

    void showTable(TruthTable table) {
        shown = table;
        grid.setModel(new TruthTableModel(table));
        banner.setVisible(table.hasFeedback());
        summary.setText(TruthTableMessages.summary(table));
        status.setText(" ");
        cancel.setVisible(false);
        copy.setEnabled(true);
        export.setEnabled(true);
    }

    /** A line instead of the progress (cancelled, failed). */
    void showMessage(String message) {
        status.setText(message);
        cancel.setVisible(false);
    }

    /** Highlights {@code row} of the table shown and scrolls to it; empty: no highlight. */
    void showCurrentRow(OptionalInt row) {
        if (grid.getModel() instanceof TruthTableModel model) {
            model.setCurrentRow(row);
            row.ifPresent(index -> grid.scrollRectToVisible(grid.getCellRect(index, 0, true)));
        }
    }

    /** Whether a double-click on a row tries it in the circuit; the hint line shows only then. */
    void allowTryingRows(boolean allowed) {
        tryingAllowed = allowed;
        tryHint.setVisible(allowed);
    }

    /** «Abrir en el asistente de Karnaugh», enabled when {@code refusal} is empty, else with it as its tooltip. */
    void offerWizard(Optional<String> refusal) {
        wizard.setVisible(true);
        wizard.setEnabled(refusal.isEmpty());
        wizard.setToolTipText(refusal.orElse(null));
    }

    private void copyTable() {
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(TruthTableText.tabSeparated(shown)), null);
    }

    /**
     * Centered monospaced cells; a thicker line before the first output; unsettled rows tinted, with a tooltip; the
     * row of the live inputs in the selection color, read from the table at each paint.
     */
    static final class CellRenderer extends DefaultTableCellRenderer {

        CellRenderer() {
            setHorizontalAlignment(SwingConstants.CENTER);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            JComponent cell = (JComponent) super.getTableCellRendererComponent(table, value, isSelected, hasFocus,
                    row, column);
            TruthTableModel model = (TruthTableModel) table.getModel();
            boolean settled = model.isSettled(row);
            if (!isSelected) {
                // setForeground on a DefaultTableCellRenderer is remembered for every later cell: set it on each one.
                boolean current = model.isCurrent(row);
                cell.setForeground(current ? table.getSelectionForeground() : table.getForeground());
                cell.setBackground(current ? table.getSelectionBackground()
                        : settled ? table.getBackground() : mix(table.getBackground(), Color.ORANGE));
            }
            cell.setToolTipText(settled ? null : TruthTableMessages.unsettledTooltip());
            cell.setBorder(column == model.firstOutputColumn()
                    ? BorderFactory.createMatteBorder(0, 2, 0, 0, table.getGridColor())
                    : BorderFactory.createEmptyBorder(0, 2, 0, 0));
            return cell;
        }

        private static Color mix(Color base, Color tint) {
            return new Color((base.getRed() * 3 + tint.getRed()) / 4, (base.getGreen() * 3 + tint.getGreen()) / 4,
                    (base.getBlue() * 3 + tint.getBlue()) / 4);
        }
    }
}
