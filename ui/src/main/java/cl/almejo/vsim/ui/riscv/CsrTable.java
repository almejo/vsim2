package cl.almejo.vsim.ui.riscv;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.computer.riscv.Rv32Csr;
import cl.almejo.vsim.ui.gameboy.RefreshWhileShown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.RiscvCoreTexts;

import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Supplier;

/**
 * Every control register of the processor with its name and value, live: the ones a program uses first, the event
 * counters (which only read 0 here) at the end.
 */
final class CsrTable extends JScrollPane {

    private static final int VISIBLE_ROWS = 12;
    private static final int REFRESH_MILLISECONDS = 200;
    private static final String EVENT_PREFIX = "mhpm";
    private static final String NO_VALUE = "—";

    private final Model model;

    CsrTable(Supplier<VisibleState> source) {
        model = new Model(source);
        JTable table = new JTable(model);
        table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, table.getFont().getSize()));
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName(Messages.text("riscvCore.inspector.csr"));
        table.setPreferredScrollableViewportSize(new Dimension(table.getPreferredSize().width,
                VISIBLE_ROWS * table.getRowHeight()));
        setViewportView(table);
        RefreshWhileShown.attach(this, REFRESH_MILLISECONDS, model::refresh);
    }

    /** The addresses in the order of the rows. */
    private static List<Integer> addresses() {
        List<Integer> ordered = new ArrayList<>(Rv32Csr.addresses());
        ordered.sort((first, second) -> Boolean.compare(isEventCounter(first), isEventCounter(second)));
        return ordered;
    }

    private static boolean isEventCounter(int address) {
        return Rv32Csr.name(address).startsWith(EVENT_PREFIX);
    }

    private static final class Model extends AbstractTableModel {

        private final Supplier<VisibleState> source;
        private final List<Integer> rows = addresses();
        private VisibleState shown;

        Model(Supplier<VisibleState> source) {
            this.source = source;
            this.shown = source.get();
        }

        /** Takes the latest state; the rows are drawn again only when it is another. */
        void refresh() {
            VisibleState latest = source.get();
            if (!latest.equals(shown)) {
                shown = latest;
                fireTableRowsUpdated(0, rows.size() - 1);
            }
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return 2;
        }

        @Override
        public String getColumnName(int column) {
            return Messages.text(column == 0 ? "riscvCore.inspector.csrName" : "riscvCore.inspector.csrValue");
        }

        @Override
        public Object getValueAt(int row, int column) {
            int address = rows.get(row);
            if (column == 0) {
                return Rv32Csr.name(address);
            }
            OptionalInt value = shown instanceof RiscvCoreState core ? core.state().csr(address) : OptionalInt.empty();
            return value.isPresent() ? RiscvCoreTexts.hex(value.getAsInt()) : NO_VALUE;
        }
    }
}
