package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.machine.convert.ConversionPlan;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import net.miginfocom.swing.MigLayout;

import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.util.Optional;

/**
 * Step 3 «Tabla de transición»: one row per code and input combination, where the machine goes and, with JK or T, what
 * each flip-flop needs; the note under it says what the unused codes are, or why one flip-flop per state lists only
 * its states. A table too long to list says so: step 4 has its equations.
 */
final class TableStep extends JPanel {

    private final ConversionAssistantModel model;
    private final JTextArea help = Paragraphs.of("");
    private final JTable table = new JTable();
    private final JTextArea note = Paragraphs.of("");
    private ConversionPlan shown;

    TableStep(ConversionAssistantModel model) {
        super(new MigLayout("insets 12, fill, wrap 1", "[grow, fill]", "[][grow, fill][]"));
        this.model = model;
        table.setEnabled(false);
        table.getTableHeader().setReorderingAllowed(false);
        add(help, "wmin 100");
        add(new JScrollPane(table));
        add(note, "wmin 100");
        refresh();
    }

    void refresh() {
        Optional<ConversionPlan> plan = model.preview().map(ConversionAssistantModel.Preview::plan);
        if (plan.isEmpty() || plan.get() == shown) {
            return;
        }
        shown = plan.get();
        help.setText(ConversionTexts.tableHelp(shown.options().flipFlops()));
        table.setModel(new TransitionTableModel(model.machine(), shown.table()));
        note.setText(shown.table().listed() ? ConversionTexts.tableNote(shown.codes(), model.machine())
                : Messages.format("machine.convert.table.tooBig", shown.table().rowCount()));
    }

    JTable table() {
        return table;
    }

    String noteText() {
        return note.getText();
    }
}
