package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.i18n.Messages;
import com.formdev.flatlaf.util.UIScale;
import cl.almejo.vsim.ui.theme.ReadableColors;
import cl.almejo.vsim.ui.theme.ThemeColors;
import net.miginfocom.swing.MigLayout;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import java.util.function.Consumer;

/**
 * The help folded in the import window: the command that makes the JSON by hand, for the level the window has chosen
 * and for the kind of file the small list picks ({@code .v} or {@code .sv}), in a code box with its «Copiar» button in
 * the bottom right corner. One command at a time keeps the window short enough for a small screen.
 */
public final class VerilogHelpPanel extends JPanel {

    /** Unscaled pixels at 100 %. */
    private static final int TOP_MARGIN = 8;
    private static final int ROW_GAP = 6;
    private static final int BOX_PADDING = 8;
    private static final int BOX_ARC = 6;
    /** How much smaller than the interface font the command is drawn, so it wraps in fewer lines. */
    private static final float COMMAND_FONT_SHRINK = 0.92f;

    /**
     * The box the command sits in: a field's background and a thin border, both asked of the theme each time it
     * paints, so a change of theme recolours it.
     */
    private static final class CodeBox extends JPanel {

        CodeBox() {
            super(new MigLayout("insets " + UIScale.scale(BOX_PADDING) + ", wrap 1, gapy " + UIScale.scale(ROW_GAP),
                    "[grow, fill]"));
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int arc = UIScale.scale(BOX_ARC);
                painter.setColor(fieldBackground());
                painter.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                painter.setColor(ThemeColors.ui("Component.borderColor", ReadableColors.mutedText()));
                painter.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
            } finally {
                painter.dispose();
            }
        }

        private static Color fieldBackground() {
            return ThemeColors.ui("TextField.background", ReadableColors.panelBackground());
        }
    }

    /** A command to copy: read-only, monospaced, wrapped between words, as tall as its lines at a fixed width. */
    private static final class CommandText extends JTextArea {

        private final int width;

        CommandText(int width) {
            super("");
            this.width = width;
            setEditable(false);
            setLineWrap(true);
            setWrapStyleWord(true);
            setOpaque(false);
        }

        @Override
        public void updateUI() {
            super.updateUI();
            Font base = UIManager.getFont("TextArea.font");
            if (base != null) {
                setFont(new Font(Font.MONOSPACED, Font.PLAIN, Math.round(base.getSize() * COMMAND_FONT_SHRINK)));
            }
        }

        /** Wrapping needs a width to count lines at: this is the one the box gives it. */
        @Override
        public Dimension getPreferredSize() {
            setSize(width, Short.MAX_VALUE);
            return new Dimension(width, super.getPreferredSize().height);
        }
    }

    private final JComboBox<String> chooser = new JComboBox<>();
    private final JTextArea command = new CommandText(UIScale.scale(Prose.UNSCALED_WIDTH - 2 * BOX_PADDING));
    private List<VerilogHelp.Command> commands = List.of();

    /** {@code clipboard} receives the text of a command when its button is pressed. */
    public VerilogHelpPanel(Consumer<String> clipboard, VerilogLevel level) {
        super(new MigLayout("insets " + UIScale.scale(TOP_MARGIN) + " 0 0 0, wrap 1, gapy " + UIScale.scale(ROW_GAP)
                + ", hidemode 3", "[grow, fill]"));
        add(Prose.block(Messages.text(VerilogImportTexts.HELP_INTRO)), Prose.width());
        add(chooserRow(), "growx 0, align left");
        CodeBox box = new CodeBox();
        box.add(command);
        JButton copy = new JButton(Messages.text(VerilogImportTexts.HELP_COPY));
        copy.addActionListener(action -> clipboard.accept(command.getText()));
        box.add(copy, "growx 0, align right");
        add(box, Prose.width());
        showLevel(level);
    }

    private JPanel chooserRow() {
        JPanel row = new JPanel(new MigLayout("insets 0, gapx related"));
        JLabel label = new JLabel(Messages.text(VerilogImportTexts.HELP_FILES));
        label.setLabelFor(chooser);
        chooser.getAccessibleContext().setAccessibleName(label.getText());
        chooser.addActionListener(action -> showSelected());
        row.add(label);
        row.add(chooser);
        return row;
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
}
