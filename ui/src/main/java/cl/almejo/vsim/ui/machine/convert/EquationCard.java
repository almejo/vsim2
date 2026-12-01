package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.ui.karnaugh.ColoredExpression;
import cl.almejo.vsim.ui.karnaugh.GroupChip;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One equation of step 4 without a map: the signal's name as the title, the equation large with each term in its
 * Karnaugh group colour, and below one line per term: its colour chip, the term and what it means in state words (the
 * bits it came from in the tooltip).
 */
final class EquationCard extends JPanel {

    /**
     * One line under the equation.
     *
     * @param colorIndex  the palette colour of the term; -1 for a plain line without a chip
     * @param term        the term as written in the equation (empty for a plain line)
     * @param explanation what it says, in state words
     * @param bits        the same in bits («Q2 = 0, N = 1»), for the tooltip; empty when there is none
     */
    record Line(int colorIndex, String term, String explanation, String bits) {

        Line {
            Objects.requireNonNull(term, "term");
            Objects.requireNonNull(explanation, "explanation");
            Objects.requireNonNull(bits, "bits");
        }

        /** A line without chip or term: the words of an equation read from arrows. */
        static Line plain(String words) {
            return new Line(-1, "", words, "");
        }
    }

    private final String title;
    private final ColoredExpression equation;
    private final List<Line> lines;

    EquationCard(String title, ColoredExpression equation, List<Line> lines) {
        super(new MigLayout("insets 8 12 8 12, fillx, wrap 1", "[grow, fill]"));
        this.title = Objects.requireNonNull(title, "title");
        this.equation = Objects.requireNonNull(equation, "equation");
        this.lines = List.copyOf(lines);
        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, titleLabel.getFont().getSize2D() * 1.1f));
        add(titleLabel);
        JScrollPane equationScroll = new JScrollPane(equation, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        equationScroll.setBorder(BorderFactory.createEmptyBorder());
        equationScroll.setOpaque(false);
        equationScroll.getViewport().setOpaque(false);
        add(equationScroll, "wmin 100");
        this.lines.forEach(line -> add(row(line), "wmin 100, gapleft 4"));
    }

    private static JPanel row(Line line) {
        JPanel row = new JPanel(new MigLayout("insets 0, fillx, aligny center", "[][][grow, fill]"));
        row.setOpaque(false);
        List<JComponent> parts = new ArrayList<>();
        if (line.colorIndex() >= 0) {
            parts.add(new GroupChip(line.colorIndex()));
            parts.add(new JLabel(line.term()));
            parts.forEach(row::add);
        }
        JTextArea explanation = Paragraphs.of(line.explanation());
        parts.add(explanation);
        row.add(explanation, line.colorIndex() >= 0 ? "wmin 100" : "skip 2, wmin 100");
        if (!line.bits().isEmpty()) {
            row.setToolTipText(line.bits());
            parts.forEach(part -> part.setToolTipText(line.bits()));
        }
        return row;
    }

    String title() {
        return title;
    }

    ColoredExpression equation() {
        return equation;
    }

    List<Line> lines() {
        return lines;
    }
}
