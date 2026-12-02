package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import java.awt.Font;
import java.util.function.Consumer;

/**
 * The help the chooser shows: the commands that make the JSON, each with a «Copiar» button, and how to install
 * Yosys. The commands come from {@link VerilogHelp}.
 */
public final class VerilogHelpPanel extends JPanel {

    private static final String TEXT_WIDTH = "w 340!";
    private static final String GAP_BEFORE_COMMAND = "gaptop 6";
    private static final String GAP_BEFORE_INSTALL = "gaptop 8, " + TEXT_WIDTH;
    private static final String RIGHT_ALIGNED = "align right";

    /** {@code clipboard} receives the text of a command when its button is pressed. */
    public VerilogHelpPanel(Consumer<String> clipboard) {
        super(new MigLayout("insets 8, wrap 1, gapy 4", "[grow, fill]"));
        JLabel title = new JLabel(Messages.text(VerilogImportTexts.HELP_TITLE));
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        add(title);
        add(proseBlock(Messages.text(VerilogImportTexts.HELP_INTRO)), TEXT_WIDTH);
        for (VerilogHelp.Command command : VerilogHelp.commands()) {
            add(new JLabel(command.label()), GAP_BEFORE_COMMAND);
            add(commandBlock(command.text()), TEXT_WIDTH);
            JButton copy = new JButton(Messages.text(VerilogImportTexts.HELP_COPY));
            copy.addActionListener(action -> clipboard.accept(command.text()));
            add(copy, RIGHT_ALIGNED);
        }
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
