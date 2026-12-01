package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Term;
import cl.almejo.vsim.core.logic.TermText;
import cl.almejo.vsim.core.logic.TruthTableSpec;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * One minimized expression, «F = B'C + BD», with each term painted in its group's colour (read at paint time, so a
 * theme change recolours it) and the rest in the theme's text colour.
 */
public final class ColoredExpression extends JComponent {

    /** A piece of the text: a term with its palette colour, or plain text ({@code colorIndex} -1). */
    public record Run(String text, int colorIndex) {
    }

    private static final float SIZE_FACTOR = 1.5f;
    private static final int PADDING = 4;

    private final List<Run> runs;

    public ColoredExpression(List<Run> runs) {
        this.runs = List.copyOf(runs);
    }

    /**
     * The runs of output {@code output} of {@code minimization}: «F = » plain, then each term in the palette colour
     * {@code colorOfTerm} gives for its index; constants and the joining signs plain. The Karnaugh assistant's
     * expression and the machine conversion's equations share it.
     */
    public static List<Run> runsOf(Minimization minimization, int output, IntUnaryOperator colorOfTerm) {
        TruthTableSpec spec = minimization.spec();
        List<Term> terms = minimization.outputs().get(output).terms();
        boolean sumOfProducts = minimization.form() == Minimization.Form.SUM_OF_PRODUCTS;
        List<Run> runs = new ArrayList<>();
        String outputName = spec.outputNames().get(output);
        if (terms.isEmpty() || terms.getFirst().mask() == 0) {
            runs.add(new Run(TermText.expression(minimization, output), -1));
            return runs;
        }
        runs.add(new Run(outputName + " = ", -1));
        for (int index = 0; index < terms.size(); index++) {
            Term term = terms.get(index);
            String text;
            if (sumOfProducts) {
                if (index > 0) {
                    runs.add(new Run(" + ", -1));
                }
                text = TermText.product(term, spec.inputNames());
            } else if (terms.size() == 1) {
                // A product of one sum goes without parentheses, as TermText.expression writes it.
                text = TermText.expression(outputName, minimization.form(), terms, spec.inputNames())
                        .substring(outputName.length() + 3);
            } else {
                if (index > 0) {
                    String separator = TermText.sumSeparator(terms.get(index - 1), term, spec.inputNames());
                    if (!separator.isEmpty()) {
                        runs.add(new Run(separator, -1));
                    }
                }
                text = TermText.sum(term, spec.inputNames());
            }
            runs.add(new Run(text, colorOfTerm.applyAsInt(index)));
        }
        return runs;
    }

    public List<Run> runs() {
        return runs;
    }

    public String text() {
        StringBuilder text = new StringBuilder();
        runs.forEach(run -> text.append(run.text()));
        return text.toString();
    }

    private Font expressionFont() {
        Font base = getFont() != null ? getFont() : new Font(Font.DIALOG, Font.PLAIN, 12);
        return base.deriveFont(Font.BOLD, base.getSize2D() * SIZE_FACTOR);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(expressionFont());
        return new Dimension(metrics.stringWidth(text()) + 2 * PADDING, metrics.getHeight() + 2 * PADDING);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        try {
            graphics2D.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics2D.setFont(expressionFont());
            FontMetrics metrics = graphics2D.getFontMetrics();
            boolean dark = WizardColors.dark();
            int x = PADDING;
            int y = PADDING + metrics.getAscent();
            for (Run run : runs) {
                graphics2D.setColor(run.colorIndex() < 0 ? WizardColors.foreground()
                        : GroupPalette.color(run.colorIndex(), dark));
                graphics2D.drawString(run.text(), x, y);
                x += metrics.stringWidth(run.text());
            }
        } finally {
            graphics2D.dispose();
        }
    }
}
