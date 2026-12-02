package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.Window;
import java.util.List;

/**
 * What Yosys said when it refused the Verilog: how many errors, each as «archivo:línea — texto», and «Ver salida de
 * Yosys» to unfold the whole output. Nothing was imported.
 */
final class VerilogErrorsPanel extends JPanel {

    private static final int LIST_ROWS = 6;
    private static final int OUTPUT_ROWS = 10;
    private static final int COLUMNS = 56;

    private final JScrollPane output;
    private final JTextArea list;
    private final JButton showOutput = new JButton(Messages.text(VerilogImportTexts.ERRORS_SHOW_OUTPUT));

    VerilogErrorsPanel(List<YosysMessage> errors, String log) {
        super(new MigLayout("insets dialog, wrap 1, gapy related", "[grow, fill]"));
        add(Prose.block(Messages.format(VerilogImportTexts.ERRORS_INTRO, errors.size())), Prose.width());
        list = readOnly(String.join("\n", errors.stream().map(VerilogErrorsPanel::line).toList()), LIST_ROWS);
        add(new JScrollPane(list));
        JTextArea full = readOnly(log, OUTPUT_ROWS);
        output = new JScrollPane(full);
        output.setVisible(false);
        showOutput.addActionListener(action -> toggleOutput());
        add(showOutput, "align left");
        add(output);
    }

    private void toggleOutput() {
        output.setVisible(!output.isVisible());
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.pack();
            DialogButtons.fitToScreen(window);
        }
    }

    /** {@code file:line — text}, or just the text when Yosys names no place. */
    static String line(YosysMessage message) {
        return switch (message.kind()) {
            case FROM_YOSYS -> yosysLine(message);
            case EXIT_CODE -> Messages.format(VerilogImportTexts.ERRORS_EXIT_CODE, message.text());
            case NO_OUTPUT -> Messages.text(VerilogImportTexts.ERRORS_NO_OUTPUT);
            case NOT_A_NETLIST -> Messages.text(VerilogImportTexts.ERRORS_NOT_A_NETLIST);
        };
    }

    private static String yosysLine(YosysMessage message) {
        if (message.file().isEmpty()) {
            return message.text();
        }
        String place = message.file().get() + message.line().stream().mapToObj(number -> ":" + number)
                .findFirst().orElse("");
        return Messages.format(VerilogImportTexts.ERRORS_LINE, place, message.text());
    }

    private static JTextArea readOnly(String text, int rows) {
        JTextArea area = new JTextArea(text, rows, COLUMNS);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setCaretPosition(0);
        return area;
    }

    String listedText() {
        return list.getText();
    }

    JButton showOutputButton() {
        return showOutput;
    }

    boolean outputShown() {
        return output.isVisible();
    }
}
