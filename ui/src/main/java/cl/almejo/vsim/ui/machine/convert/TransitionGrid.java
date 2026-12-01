package cl.almejo.vsim.ui.machine.convert;

import javax.swing.BorderFactory;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableColumn;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * The transition table made easy to read: the rows of one state share a background and neighbour states alternate
 * between two shades, a vertical line separates the column groups, the row under the pointer is marked, a clicked row
 * stays selected (up and down move it) and the state-name columns are as wide as their longest name. Colours are read
 * from the table at paint time, so both themes work.
 */
final class TransitionGrid extends JTable {

    private static final int PADDING = 12;
    private static final int MINIMUM_BIT_WIDTH = 28;
    private static final float FIRST_BAND_SHARE = 0.03f;
    private static final float SECOND_BAND_SHARE = 0.09f;
    private static final float HOVER_SHARE = 0.22f;
    private static final float SEPARATOR_SHARE = 0.45f;

    private int hoveredRow = -1;

    TransitionGrid() {
        setRowSelectionAllowed(true);
        setColumnSelectionAllowed(false);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        setShowGrid(false);
        setIntercellSpacing(new Dimension(0, 0));
        setAutoResizeMode(AUTO_RESIZE_OFF);
        getTableHeader().setReorderingAllowed(false);
        setDefaultRenderer(Object.class, new BandRenderer());
        MouseAdapter pointer = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                hover(rowAtPoint(event.getPoint()));
            }

            @Override
            public void mouseExited(MouseEvent event) {
                hover(-1);
            }
        };
        addMouseMotionListener(pointer);
        addMouseListener(pointer);
    }

    /** Shows {@code model} with its columns sized: state names whole, bits narrow. */
    void show(TransitionTableModel model) {
        setModel(model);
        hoveredRow = -1;
        FontMetrics metrics = getFontMetrics(getFont());
        FontMetrics headerMetrics = getTableHeader().getFontMetrics(getTableHeader().getFont());
        for (int column = 0; column < model.getColumnCount(); column++) {
            int widest = headerMetrics.stringWidth(model.getColumnName(column));
            boolean name = model.isStateName(column);
            if (name) {
                for (int row = 0; row < model.getRowCount(); row++) {
                    widest = Math.max(widest, metrics.stringWidth(String.valueOf(model.getValueAt(row, column))));
                }
            }
            TableColumn tableColumn = getColumnModel().getColumn(column);
            int width = widest + PADDING * 2;
            tableColumn.setPreferredWidth(name ? width : Math.max(MINIMUM_BIT_WIDTH, width));
            tableColumn.setWidth(tableColumn.getPreferredWidth());
        }
    }

    void hover(int row) {
        if (row != hoveredRow) {
            hoveredRow = row;
            repaint();
        }
    }

    int hoveredRow() {
        return hoveredRow;
    }

    /** The background of band {@code band} (0 or 1): the table's own colour with a touch of its text colour. */
    Color bandColor(int band) {
        return blend(getBackground(), getForeground(), band == 0 ? FIRST_BAND_SHARE : SECOND_BAND_SHARE);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() != null && getParent().getWidth() > getPreferredSize().width;
    }

    private static Color blend(Color base, Color tint, float share) {
        int red = Math.round(base.getRed() * (1 - share) + tint.getRed() * share);
        int green = Math.round(base.getGreen() * (1 - share) + tint.getGreen() * share);
        int blue = Math.round(base.getBlue() * (1 - share) + tint.getBlue() * share);
        return new Color(red, green, blue);
    }

    private final class BandRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected, boolean focused,
                int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            TransitionTableModel model = (TransitionTableModel) table.getModel();
            Color background = bandColor(model.bandOf(row));
            Color foreground = table.getForeground();
            if (selected) {
                background = table.getSelectionBackground();
                foreground = table.getSelectionForeground();
            } else if (row == hoveredRow) {
                background = blend(background, table.getSelectionBackground(), HOVER_SHARE);
            }
            setBackground(background);
            setForeground(foreground);
            setHorizontalAlignment(model.isStateName(column) ? SwingConstants.LEADING : SwingConstants.CENTER);
            int line = column > 0 && model.groupOf(column) != model.groupOf(column - 1) ? 1 : 0;
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, line, 0, 0,
                            blend(table.getBackground(), table.getForeground(), SEPARATOR_SHARE)),
                    BorderFactory.createEmptyBorder(0, PADDING / 2, 0, PADDING / 2)));
            return this;
        }
    }
}
