package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.GameBoyCoreTexts;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The «RAM alta interna» of a «Núcleo Game Boy (SM83)» in Propiedades, drawn like the memories' grid (the user,
 * 2026-12-22): an address column, a header with the byte columns, a cell per byte, eight a row from FF80 to FFFE. They
 * are few and readable, so all of them show at once, with no scrolling; live and read-only. IE (FFFF) is under it with
 * its five bits named. It follows the simulation with a timer and changes the grid only when the high RAM changed.
 */
final class GameBoyCoreHighRamPanel extends JPanel {

    /** The names of the parts, for tests. */
    static final String GRID_NAME = "gameBoyCore.highRam.grid";
    static final String HEADER_NAME = "gameBoyCore.highRam.header";
    static final String ENABLE_NAME = "gameBoyCore.highRam.interruptEnable";

    private static final int REFRESH_MILLISECONDS = 200;
    private static final int BYTES_PER_ROW = 8;
    private static final int ROWS = (Sm83HighRam.LAST_RAM_ADDRESS - Sm83HighRam.FIRST_ADDRESS) / BYTES_PER_ROW + 1;
    private static final int INTERRUPT_LINES = 5;
    private static final int ADDRESS_DIGITS = 4;
    private static final int BYTE_DIGITS = 2;
    /** How far the address column's text moves from the table's text to its background, as in the memories' grid. */
    private static final float MUTED_WEIGHT = 0.5f;
    /** The room beside a cell's text, before the interface size. */
    private static final int CELL_AIR = 14;

    private final transient Supplier<VisibleState> state;
    private final Bytes bytes = new Bytes();
    private final List<JLabel> enableLines = new ArrayList<>();
    private final Timer refresh = new Timer(REFRESH_MILLISECONDS, event -> refresh());
    private transient Sm83HighRam shown;

    /** {@code state} gives the part's latest visible state each time (a fixed one in a test). */
    GameBoyCoreHighRamPanel(Supplier<VisibleState> state) {
        super(new MigLayout("insets 0, gap 0 0, wrap 1", "[]"));
        this.state = Objects.requireNonNull(state, "state");
        setOpaque(false);
        JTable grid = new JTable(bytes);
        grid.setName(GRID_NAME);
        grid.setFocusable(false);
        grid.setRowSelectionAllowed(false);
        grid.setShowGrid(true);
        grid.setDefaultRenderer(Object.class, new CellRenderer());
        fitColumns(grid);
        grid.getAccessibleContext().setAccessibleName(Messages.text("gameBoyCore.inspector.highRam"));
        JTableHeader header = grid.getTableHeader();
        header.setName(HEADER_NAME);
        header.setReorderingAllowed(false);
        header.setResizingAllowed(false);
        add(header);
        add(grid);
        JLabel title = new JLabel(Messages.text("gameBoyCore.inspector.interruptEnable"));
        title.setName(ENABLE_NAME);
        add(title, "gaptop 8");
        for (int line = 0; line < INTERRUPT_LINES; line++) {
            JLabel label = new JLabel();
            enableLines.add(label);
            add(label);
        }
        refresh();
    }

    /**
     * Makes each column as wide as its text and a little air, as the memories' grid looks, instead of a table's wide
     * default columns: the grid is only as wide as its bytes.
     */
    private static void fitColumns(JTable grid) {
        grid.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        FontMetrics metrics = grid.getFontMetrics(new Font(Font.MONOSPACED, Font.PLAIN, grid.getFont().getSize()));
        int air = UIScale.scale(CELL_AIR);
        for (int column = 0; column < grid.getColumnCount(); column++) {
            String widest = column == 0 ? "FFFF" : "FF";
            grid.getColumnModel().getColumn(column).setPreferredWidth(metrics.stringWidth(widest) + air);
        }
    }

    /** Takes the latest state and redraws, only when the high RAM is not the one already shown. */
    void refresh() {
        if (!(state.get() instanceof GameBoyCoreState core) || core.state().highRam() == null) {
            return;
        }
        Sm83HighRam highRam = core.state().highRam();
        if (highRam.equals(shown)) {
            return;
        }
        shown = highRam;
        bytes.show(highRam);
        int enabled = highRam.interruptEnable();
        for (int bit = 0; bit < INTERRUPT_LINES; bit++) {
            enableLines.get(bit).setText(Messages.format("gameBoyCore.inspector.interruptEnableBit", bit,
                    interruptName(bit), Messages.text((enabled >> bit & 1) == 1
                            ? "gameBoyCore.inspector.enabled" : "gameBoyCore.inspector.disabled")));
        }
    }

    /** The name of bit {@code bit} of IE and IF: the interrupt it enables. */
    private static String interruptName(int bit) {
        return switch (bit) {
            case 0 -> Messages.text("gameBoyCore.interrupt.vblank");
            case 1 -> Messages.text("gameBoyCore.interrupt.lcd");
            case 2 -> Messages.text("gameBoyCore.interrupt.timer");
            case 3 -> Messages.text("gameBoyCore.interrupt.serial");
            default -> Messages.text("gameBoyCore.interrupt.buttons");
        };
    }

    @Override
    public void addNotify() {
        super.addNotify();
        refresh.start();
    }

    @Override
    public void removeNotify() {
        refresh.stop();
        super.removeNotify();
    }

    /** The grid's cells: the row's address, then its eight bytes; past FFFE (IE has its own lines) a cell is empty. */
    private static final class Bytes extends AbstractTableModel {

        private transient Sm83HighRam highRam = Sm83HighRam.empty();

        void show(Sm83HighRam shownRam) {
            highRam = shownRam;
            fireTableDataChanged();
        }

        @Override
        public int getRowCount() {
            return ROWS;
        }

        @Override
        public int getColumnCount() {
            return 1 + BYTES_PER_ROW;
        }

        @Override
        public String getColumnName(int column) {
            return column == 0 ? "" : Integer.toHexString(column - 1).toUpperCase(Locale.ROOT);
        }

        @Override
        public Object getValueAt(int row, int column) {
            int rowAddress = Sm83HighRam.FIRST_ADDRESS + row * BYTES_PER_ROW;
            if (column == 0) {
                return GameBoyCoreTexts.hex(rowAddress, ADDRESS_DIGITS);
            }
            int address = rowAddress + column - 1;
            return address > Sm83HighRam.LAST_RAM_ADDRESS ? "" : GameBoyCoreTexts.hex(highRam.at(address), BYTE_DIGITS);
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }

    /** Monospaced centred cells, the address column dimmed like the memories' grid; colours read when painting. */
    private static final class CellRenderer extends DefaultTableCellRenderer {

        @Override
        public java.awt.Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                boolean focused, int row, int column) {
            super.getTableCellRendererComponent(table, value, false, false, row, column);
            setFont(new Font(Font.MONOSPACED, Font.PLAIN, table.getFont().getSize()));
            setHorizontalAlignment(SwingConstants.CENTER);
            Color background = table.getBackground();
            setBackground(background);
            setForeground(column == 0 ? blend(table.getForeground(), background) : table.getForeground());
            return this;
        }

        private static Color blend(Color base, Color tint) {
            float keep = 1 - MUTED_WEIGHT;
            return new Color(Math.round(base.getRed() * keep + tint.getRed() * MUTED_WEIGHT),
                    Math.round(base.getGreen() * keep + tint.getGreen() * MUTED_WEIGHT),
                    Math.round(base.getBlue() * keep + tint.getBlue() * MUTED_WEIGHT));
        }
    }
}
