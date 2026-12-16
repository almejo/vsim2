package cl.almejo.vsim.ui.importreport;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.VerticalScrollPanel;
import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.font.TextAttribute;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The content of the report window: the summary on top and, in a scroll pane, the report: a heading per circuit, a
 * smaller one per kind, each explanation once as wrapping text and under it the places it applies to. A place that is
 * a part of the document is a link-like button that goes to the part ({@link ReportHost#goTo}); the others are plain
 * text. The text wraps to the window's width, so the window can be resized freely.
 */
public final class ImportReportPanel extends JPanel {

    /** The widest the window asks for (the text wraps to it) and the tallest (a longer report scrolls). */
    private static final int MOST_WIDTH = 720;
    private static final int MOST_HEIGHT = 480;
    private static final int LEAST_WIDTH = 360;
    private static final int SCROLL_BAR_ALLOWANCE = 20;
    /** Air so a line measured to the pixel does not wrap on rounding. */
    private static final int SLACK = 16;
    /** The deepest indent a row has in the content (a place under its explanation), with some air. */
    private static final int INDENT = 36;
    /**
     * The gap {@code BorderLayout(0, 8)} leaves between the summary and the report, and the border a short report has.
     */
    private static final int SUMMARY_GAP = 8;
    private static final int SHORT_REPORT_EDGE = 2;

    private final List<JButton> placeButtons = new ArrayList<>();
    private final JTextArea summaryText;
    private final JComponent content;

    public ImportReportPanel(String summary, ImportReport report, ReportHost host) {
        super(new BorderLayout(0, SUMMARY_GAP));
        setBorder(BorderFactory.createEmptyBorder(10, 12, 6, 12));
        summaryText = text(summary);
        add(summaryText, BorderLayout.NORTH);
        content = content(report, host);
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
    }

    /**
     * The size of what the report says: as wide as its longest line up to {@value #MOST_WIDTH} (the text wraps there),
     * as tall as that makes it up to {@value #MOST_HEIGHT} (then it scrolls). The window packs to this. Measuring a
     * wrapping text needs it to be that wide, so this briefly sizes the content and puts it back (see
     * {@link #heightAt}): it runs on the event thread only, and what it leaves is what a layout pass would redo.
     */
    @Override
    public Dimension getPreferredSize() {
        Insets insets = getInsets();
        int chrome = insets.left + insets.right;
        int natural = Math.max(naturalWidth(summaryText), naturalWidth(content)) + chrome + SLACK;
        int width = Math.max(LEAST_WIDTH, Math.min(MOST_WIDTH, natural));
        int inner = width - chrome;
        int summaryHeight = heightAt(summaryText, inner);
        int contentHeight = heightAt(content, inner - SCROLL_BAR_ALLOWANCE);
        boolean scrolls = contentHeight > MOST_HEIGHT;
        int bodyHeight = Math.min(contentHeight, MOST_HEIGHT);
        return new Dimension(width, insets.top + insets.bottom + summaryHeight + SUMMARY_GAP
                + bodyHeight + (scrolls ? 0 : SHORT_REPORT_EDGE));
    }

    /**
     * The width the widest line of {@code component} would take unwrapped, with the indent of its row. (A wrapping
     * text area answers its current width, so the lines are measured by their font.)
     */
    private static int naturalWidth(Component component) {
        int widest = 0;
        if (component instanceof JTextArea area) {
            widest = area.getFontMetrics(area.getFont()).stringWidth(area.getText());
        } else if (component instanceof Container container && container.getComponentCount() > 0) {
            for (Component child : container.getComponents()) {
                widest = Math.max(widest, naturalWidth(child) + (component instanceof JPanel ? INDENT : 0));
            }
        } else {
            widest = component.getPreferredSize().width;
        }
        return widest;
    }

    /** The height {@code component} needs at {@code width}: wrapping text, so only known once it is that wide. */
    private static int heightAt(JComponent component, int width) {
        component.setSize(width, 1);
        layoutRecursively(component); // gives each wrapping text its width, so it knows how tall it is...
        invalidateRecursively(component); // ...which the layouts must ask again, not answer from their caches
        int height = component.getPreferredSize().height;
        component.setSize(0, 0);
        invalidateRecursively(component);
        return height;
    }

    private static void invalidateRecursively(Container container) {
        container.invalidate();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                invalidateRecursively(inner);
            }
        }
    }

    private static void layoutRecursively(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layoutRecursively(inner);
            }
        }
    }

    /** The buttons that go to a part, in the order they are listed. */
    public List<JButton> placeButtons() {
        return List.copyOf(placeButtons);
    }

    private JComponent content(ImportReport report, ReportHost host) {
        JPanel content = new VerticalScrollPanel(new MigLayout("insets 0, wrap 1, fillx, gapy 2", "[grow, fill]"),
                false);
        for (ImportReport.CircuitGroup circuit : report.circuits()) {
            JLabel circuitLabel = new JLabel(circuit.title());
            circuitLabel.setFont(circuitLabel.getFont().deriveFont(Font.BOLD, circuitLabel.getFont().getSize2D() + 2));
            if (circuit.place().isPresent()) {
                // its own row panel: the content column grows, which would push the link away from the heading
                JPanel heading = new JPanel(new MigLayout("insets 0, gapx 8", "[][]"));
                heading.setOpaque(false);
                heading.add(circuitLabel);
                heading.add(place(circuit.place().get(), host));
                content.add(heading, "gaptop 10, growx 0, alignx left");
            } else {
                content.add(circuitLabel, "gaptop 10");
            }
            for (ImportReport.KindGroup kind : circuit.kinds()) {
                JLabel kindLabel = new JLabel(kind.title());
                kindLabel.setFont(kindLabel.getFont().deriveFont(Font.BOLD));
                content.add(kindLabel, "gaptop 6, gapleft 8");
                for (ImportReport.Entry entry : kind.entries()) {
                    content.add(text(entry.explanation()), "gaptop 4, gapleft 16, wmin 0");
                    for (ImportReport.Place place : entry.places()) {
                        content.add(place(place, host), "gapleft 32");
                    }
                }
            }
        }
        if (!report.information().isEmpty()) {
            JLabel title = new JLabel(Messages.text(ImportReportTexts.INFORMATION_TITLE));
            title.setFont(title.getFont().deriveFont(Font.BOLD));
            content.add(title, report.circuits().isEmpty() ? "gaptop 4" : "gaptop 14");
            for (String line : report.information()) {
                content.add(text(line), "gaptop 2, gapleft 8, wmin 0");
            }
        }
        return content;
    }

    private static JTextArea text(String explanation) {
        JTextArea area = new JTextArea(explanation);
        area.setEditable(false);
        area.setFocusable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setBorder(null);
        return area;
    }

    private JComponent place(ImportReport.Place place, ReportHost host) {
        if (place.element().isEmpty()) {
            return new JLabel(place.text());
        }
        ElementId element = place.element().get();
        JButton button = new JButton(place.text());
        button.setToolTipText(Messages.text(ImportReportTexts.PLACE_TOOLTIP));
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setMargin(new Insets(0, 0, 0, 0));
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setFont(button.getFont().deriveFont(Map.of(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON)));
        button.addActionListener(action -> host.goTo(element));
        placeButtons.add(button);
        return button;
    }
}
