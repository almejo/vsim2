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

    /** {@code clipboard} receives the text of a command when its button is pressed. */
    public VerilogHelpPanel(Consumer<String> clipboard) {
        super(new MigLayout("insets 8, wrap 1, gapy 4", "[grow, fill]"));
        JLabel title = new JLabel(Messages.text(VerilogImportTexts.HELP_TITLE));
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        add(title);
        add(wrapped(Messages.text(VerilogImportTexts.HELP_INTRO), false), TEXT_WIDTH);
        for (VerilogHelp.Command command : VerilogHelp.commands()) {
            add(new JLabel(command.label()), "gaptop 6");
            add(wrapped(command.text(), true), TEXT_WIDTH);
            JButton copy = new JButton(Messages.text(VerilogImportTexts.HELP_COPY));
            copy.addActionListener(action -> clipboard.accept(command.text()));
            add(copy, "align right");
        }
        add(wrapped(Messages.text(VerilogImportTexts.HELP_INSTALL), false), "gaptop 8, " + TEXT_WIDTH);
    }

    /** A read-only block of text that wraps; the colours and fonts are the look and feel's, read when it is made. */
    private static JTextArea wrapped(String text, boolean monospaced) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(!monospaced);
        area.setOpaque(monospaced);
        Font base = UIManager.getFont("TextArea.font");
        if (monospaced && base != null) {
            area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, base.getSize()));
        }
        return area;
    }
}
