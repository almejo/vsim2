package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import java.awt.Font;
import java.util.List;
import java.util.function.Consumer;

/**
 * The help folded in the import window: the command that makes the JSON by hand, for the level the window has chosen
 * and for the kind of file the list picks ({@code .v} or {@code .sv}), with its «Copiar» button. One command at a time
 * keeps the window short enough for a small screen.
 */
public final class VerilogHelpPanel extends JPanel {

    private static final String TEXT_WIDTH = "w 360!";
    private static final String GAP_BEFORE_COMMAND = "gaptop 6";
    private static final String RIGHT_ALIGNED = "align right";
    /** Lines kept for the command: the longest one wraps to about six at the panel's width. */
    private static final int COMMAND_ROWS = 7;

    private final JComboBox<String> chooser = new JComboBox<>();
    private final JTextArea command = commandBlock();
    private List<VerilogHelp.Command> commands = List.of();

    /** {@code clipboard} receives the text of a command when its button is pressed. */
    public VerilogHelpPanel(Consumer<String> clipboard, VerilogLevel level) {
        super(new MigLayout("insets 8 0 0 0, wrap 1, gapy 4, hidemode 3", "[grow, fill]"));
        add(proseBlock(Messages.text(VerilogImportTexts.HELP_INTRO)), TEXT_WIDTH);
        add(chooser, GAP_BEFORE_COMMAND + ", " + TEXT_WIDTH);
        command.setRows(COMMAND_ROWS);
        add(command, TEXT_WIDTH);
        chooser.addActionListener(action -> showSelected());
        JButton copy = new JButton(Messages.text(VerilogImportTexts.HELP_COPY));
        copy.addActionListener(action -> clipboard.accept(command.getText()));
        add(copy, RIGHT_ALIGNED);
        showLevel(level);
    }

    /** Shows the commands of {@code level}, keeping the kind of file the list had. */
    public void showLevel(VerilogLevel level) {
        int selected = Math.max(0, chooser.getSelectedIndex());
        commands = VerilogHelp.commands(level);
        chooser.setModel(new DefaultComboBoxModel<>(
                commands.stream().map(VerilogHelp.Command::label).toArray(String[]::new)));
        chooser.setSelectedIndex(selected);
        showSelected();
    }

    private void showSelected() {
        command.setText(commands.get(chooser.getSelectedIndex()).text());
    }

    /** A paragraph: read-only, wrapped at words, on the panel's own background. */
    private static JTextArea proseBlock(String text) {
        JTextArea area = readOnly(text);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        return area;
    }

    /** A command to copy: read-only, monospaced, wrapped anywhere, opaque like a text field. */
    private static JTextArea commandBlock() {
        JTextArea area = readOnly("");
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
