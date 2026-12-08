package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.machine.convert.ConversionPlan;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import cl.almejo.vsim.ui.karnaugh.SoftPanel;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JScrollPane;
import java.util.Optional;

/**
 * Step 3 «Tabla de transición»: one row per code and input combination, where the machine goes and, with JK or T, what
 * each flip-flop needs; the note under it says what the unused codes are, or why one flip-flop per state lists only
 * its states. A table too long to list is not drawn: an amber warning says so, with a button to step 4, which has its
 * equations.
 */
final class TableStep extends JPanel {

    private final ConversionAssistantModel model;
    private final JTextArea help = Paragraphs.of("");
    private final TransitionGrid table = new TransitionGrid();
    private final JTextArea note = Paragraphs.of("");
    private final JScrollPane tableScroll = new JScrollPane(table);
    private final JTextArea warningText = Paragraphs.of("");
    private final JButton equationsButton = new JButton(Messages.text("machine.convert.table.seeEquations"));
    private final SoftPanel warning = new SoftPanel(new MigLayout("insets 8 12 8 12, fillx, wrap 1", "[grow, fill]"),
            SoftPanel.Tone.WARNING);
    private ConversionPlan shown;

    /** @param toEquations moves the assistant to step 4, which has what a table too long to list cannot show */
    TableStep(ConversionAssistantModel model, Runnable toEquations) {
        super(new MigLayout("insets 12, fill, wrap 1, hidemode 3", "[grow, fill]", "[][grow, fill][]"));
        this.model = model;
        warning.add(warningText, Paragraphs.WRAP);
        warning.add(equationsButton, "right");
        equationsButton.addActionListener(event -> toEquations.run());
        add(help, Paragraphs.WRAP);
        add(tableScroll);
        add(warning, "growy 0, top");
        add(note, Paragraphs.WRAP);
        refresh();
    }

    void refresh() {
        Optional<ConversionPlan> plan = model.preview().map(ConversionAssistantModel.Preview::plan);
        if (plan.isEmpty() || plan.get() == shown) {
            return;
        }
        shown = plan.get();
        help.setText(ConversionTexts.tableHelp(shown.options().flipFlops()));
        boolean listed = shown.table().listed();
        table.show(new TransitionTableModel(model.machine(), shown.table()));
        tableScroll.setVisible(listed);
        warning.setVisible(!listed);
        warningText.setText(listed ? "" : Messages.format("machine.convert.table.tooBig", shown.table().rowCount()));
        note.setVisible(listed);
        note.setText(listed ? ConversionTexts.tableNote(shown.codes(), model.machine()) : warningText.getText());
        revalidate();
    }

    TransitionGrid table() {
        return table;
    }

    SoftPanel warningBanner() {
        return warning;
    }

    JScrollPane tableScroll() {
        return tableScroll;
    }

    JButton equationsButton() {
        return equationsButton;
    }

    /** What the step says under the help: the note, or the warning when the table is too long to list. */
    String noteText() {
        return warning.isVisible() ? warningText.getText() : note.getText();
    }
}
