package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import java.awt.Font;
import java.util.List;
import java.util.function.Consumer;

/**
 * The help the chooser shows: one command that makes the JSON, picked from {@link VerilogHelp}'s four (level × file
 * kind) with a list, its «Copiar» button, and how to install Yosys. One command at a time keeps the chooser short
 * enough for a small screen (the four at once made it 1234 px high and pushed «Abrir» off the screen).
 */
public final class VerilogHelpPanel extends JPanel {

    private static final String TEXT_WIDTH = "w 340!";
    private static final String GAP_BEFORE_COMMAND = "gaptop 6";
    private static final String GAP_BEFORE_INSTALL = "gaptop 8, " + TEXT_WIDTH;
    private static final String RIGHT_ALIGNED = "align right";
    /** Lines kept for the command: the longest one wraps to about six at the panel's width. */
    private static final int COMMAND_ROWS = 7;

    /** {@code clipboard} receives the text of a command when its button is pressed. */
    public VerilogHelpPanel(Consumer<String> clipboard) {
        super(new MigLayout("insets 8, wrap 1, gapy 4", "[grow, fill]"));
        JLabel title = new JLabel(Messages.text(VerilogImportTexts.HELP_TITLE));
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        add(title);
        add(proseBlock(Messages.text(VerilogImportTexts.HELP_INTRO)), TEXT_WIDTH);
        List<VerilogHelp.Command> commands = VerilogHelp.commands();
        JComboBox<String> chooser = new JComboBox<>(commands.stream().map(VerilogHelp.Command::label)
                .toArray(String[]::new));
        add(chooser, GAP_BEFORE_COMMAND + ", " + TEXT_WIDTH);
        JTextArea command = commandBlock(commands.getFirst().text());
        command.setRows(COMMAND_ROWS);
        add(command, TEXT_WIDTH);
        chooser.addActionListener(action -> command.setText(commands.get(chooser.getSelectedIndex()).text()));
        JButton copy = new JButton(Messages.text(VerilogImportTexts.HELP_COPY));
        copy.addActionListener(action -> clipboard.accept(command.getText()));
        add(copy, RIGHT_ALIGNED);
        add(proseBlock(Messages.text(VerilogImportTexts.HELP_INSTALL)), GAP_BEFORE_INSTALL);
    }

    /** A paragraph: read-only, wrapped at words, on the panel's own background. */
    private static JTextArea proseBlock(String text) {
        JTextArea area = readOnly(text);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        return area;
    }

    /** A command to copy: read-only, monospaced, wrapped anywhere, opaque like a text field. */
    private static JTextArea commandBlock(String text) {
        JTextArea area = readOnly(text);
        area.setOpaque(true);
        Font base = UIManager.getFont("TextArea.font");
        if (base != null) {
            area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, base.getSize()));
        }
        return area;
    }

    /** A read-only text area that wraps; the colours and fonts are the look and feel's, read when it is made. */
    private static JTextArea readOnly(String text) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setLineWrap(true);
        return area;
    }
}
