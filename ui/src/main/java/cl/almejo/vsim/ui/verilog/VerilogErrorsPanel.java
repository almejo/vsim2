package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.DialogButtons;
import net.miginfocom.swing.MigLayout;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What Yosys said when it refused the Verilog: how many errors, each as a row «archivo:línea — texto» (the place in
 * bold, the text wrapped at words; at most six rows show before the list scrolls), and «▸ Ver salida de Yosys», a
 * folded disclosure that unfolds the whole output in a monospaced area. Nothing was imported.
 */
final class VerilogErrorsPanel extends JPanel {

    static final String FOLD_NAME = "verilog.errors.fold";
    private static final int VISIBLE_ROWS = 6;
    private static final int OUTPUT_ROWS = 10;
    private static final String FOLD_CLOSED = "▸ ";
    private static final String FOLD_OPEN = "▾ ";
    /** Unscaled room kept for the scroll bar and the gap between a place and its text. */
    private static final int SCROLL_BAR_ROOM = 14;
    private static final int PLACE_GAP = 8;
    /** Height of a row of the list in lines of text, with its gap: what the scroll cap counts per row. */
    private static final int LINES_PER_ROW = 2;

    private final JScrollPane output;
    private final List<String> lines;
    private final String intro;
    private final JButton showOutput = new LinkButton(foldText(false), FOLD_NAME);

    VerilogErrorsPanel(List<YosysMessage> errors, String log) {
        super(new MigLayout("insets dialog, wrap 1, gapy related, hidemode 3", "[grow, fill]"));
        lines = errors.stream().map(VerilogErrorsPanel::line).toList();
        intro = introFor(errors);
        add(Prose.block(intro), Prose.width());
        add(list(errors), Prose.width());
        JTextArea full = Prose.block(log);
        full.setOpaque(true);
        full.setFont(new Font(Font.MONOSPACED, Font.PLAIN, full.getFont().getSize()));
        full.setLineWrap(true);
        full.setRows(outputRows(log, full));
        full.setCaretPosition(0);
        output = new JScrollPane(full);
        output.setVisible(false);
        showOutput.addActionListener(action -> toggleOutput());
        add(showOutput, "growx 0, alignx left");
        add(output, Prose.width());
    }

    /**
     * The lines the output takes at the dialog's width (a long line wraps), at least one and at most
     * {@link #OUTPUT_ROWS}: the area is as tall as its text and scrolls beyond that.
     */
    private static int outputRows(String log, JTextArea area) {
        int columns = Math.max(1, UIScale.scale(Prose.UNSCALED_WIDTH) / area.getFontMetrics(area.getFont())
                .charWidth('m') - 2);
        int rows = log.lines().mapToInt(line -> Math.max(1, (line.length() + columns - 1) / columns)).sum();
        return Math.max(1, Math.min(OUTPUT_ROWS, rows));
    }

    /** The errors as rows; a list longer than {@link #VISIBLE_ROWS} rows is cut there and scrolls. */
    private static JScrollPane list(List<YosysMessage> errors) {
        JPanel rows = new JPanel(new MigLayout("insets 0, wrap 2, gapy related", "[]rel[]"));
        List<JLabel> places = new ArrayList<>();
        int placeWidth = 0;
        for (YosysMessage message : errors) {
            JLabel where = new JLabel(place(message).map(place -> Messages.format(VerilogImportTexts.ERRORS_PLACE,
                    place)).orElse(""));
            where.setFont(where.getFont().deriveFont(Font.BOLD));
            places.add(where);
            placeWidth = Math.max(placeWidth, where.getPreferredSize().width);
        }
        int listWidth = UIScale.scale(Prose.UNSCALED_WIDTH) - UIScale.scale(SCROLL_BAR_ROOM);
        int textWidth = listWidth - placeWidth - UIScale.scale(PLACE_GAP);
        for (int index = 0; index < errors.size(); index++) {
            YosysMessage message = errors.get(index);
            if (place(message).isPresent()) {
                rows.add(places.get(index), "aligny top");
                rows.add(Prose.block(text(message)), "w " + textWidth + "!");
            } else {
                rows.add(Prose.block(text(message)), "span 2, w " + listWidth + "!");
            }
        }
        JScrollPane scroll = new JScrollPane(rows) {
            @Override
            public Dimension getPreferredSize() {
                Dimension size = super.getPreferredSize();
                int cap = VISIBLE_ROWS * LINES_PER_ROW * getFontMetrics(getFont()).getHeight();
                return new Dimension(size.width, Math.min(size.height, cap));
            }
        };
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(UIScale.scale(LINES_PER_ROW * LINES_PER_ROW));
        return scroll;
    }

    private void toggleOutput() {
        output.setVisible(!output.isVisible());
        showOutput.setText(foldText(output.isVisible()));
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.pack();
            DialogButtons.fitToScreen(window);
        }
    }

    private static String foldText(boolean open) {
        return (open ? FOLD_OPEN : FOLD_CLOSED) + Messages.text(VerilogImportTexts.ERRORS_SHOW_OUTPUT);
    }

    /** {@code file:line — text}, or just the text when Yosys names no place. */
    static String line(YosysMessage message) {
        return place(message).map(place -> Messages.format(VerilogImportTexts.ERRORS_LINE, place, text(message)))
                .orElseGet(() -> text(message));
    }

    /** {@code file:line} (or {@code file}) when Yosys names the place of the error. */
    private static Optional<String> place(YosysMessage message) {
        boolean named = message.kind() == YosysMessage.Kind.FROM_YOSYS
                || message.kind() == YosysMessage.Kind.MISSING_MODULE;
        if (!named || message.file().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(message.file().get() + message.line().stream().mapToObj(number -> ":" + number)
                .findFirst().orElse(""));
    }

    /** The words of the error, without its place. */
    private static String text(YosysMessage message) {
        return switch (message.kind()) {
            case FROM_YOSYS -> message.text();
            case EXIT_CODE -> Messages.format(VerilogImportTexts.ERRORS_EXIT_CODE, message.text());
            case NO_OUTPUT -> Messages.text(VerilogImportTexts.ERRORS_NO_OUTPUT);
            case NOT_A_NETLIST -> Messages.text(VerilogImportTexts.ERRORS_NOT_A_NETLIST);
            case MISSING_MODULE -> Messages.format(message.file().isPresent()
                    ? VerilogImportTexts.ERRORS_MISSING_MODULE : VerilogImportTexts.ERRORS_MISSING_MODULE_UNPLACED,
                    message.text());
            case CRASHED -> Messages.text(VerilogImportTexts.ERRORS_CRASHED);
            case FAILED -> Messages.format(VerilogImportTexts.ERRORS_FAILED, message.text());
        };
    }

    /** A crash (or a failure with no error line) alone is not «errors in the Verilog»: it has its own sentence. */
    private static String introFor(List<YosysMessage> errors) {
        boolean onlyACrash = errors.size() == 1 && (errors.getFirst().kind() == YosysMessage.Kind.CRASHED
                || errors.getFirst().kind() == YosysMessage.Kind.FAILED);
        return onlyACrash ? Messages.text(VerilogImportTexts.ERRORS_CRASH_INTRO)
                : Messages.format(VerilogImportTexts.ERRORS_INTRO, errors.size());
    }

    String introText() {
        return intro;
    }

    String listedText() {
        return String.join("\n", lines);
    }

    JButton showOutputButton() {
        return showOutput;
    }

    boolean outputShown() {
        return output.isVisible();
    }
}
