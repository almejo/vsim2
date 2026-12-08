package cl.almejo.vsim.ui.karnaugh;

import javax.swing.JTextArea;
import java.awt.Color;
import java.awt.Font;
import java.util.function.Supplier;

/**
 * The assistants' read-only text that wraps at the width it gets and looks like a label, for the assistants outside
 * this package («Convertir a circuito»).
 */
public final class Paragraphs {

    /**
     * The MigLayout constraint for a cell holding a paragraph: it may shrink to a narrow minimum width instead of the
     * width of its longest line, so the text wraps rather than stretching the window.
     */
    public static final String WRAP = "wmin 100";

    private Paragraphs() {
    }

    public static JTextArea of(String text) {
        return new Paragraph(text);
    }

    /** {@code style} is a {@link Font} style ({@code Font.BOLD}). */
    public static JTextArea of(String text, int style) {
        return new Paragraph(text, style);
    }

    /** A paragraph in the colour {@code foreground} gives at paint time (an error, a warning). */
    public static JTextArea colored(String text, Supplier<Color> foreground) {
        return new Paragraph(text) {
            @Override
            public Color getForeground() {
                // the look and feel asks while the paragraph is being made, before the field is set
                return foreground == null ? super.getForeground() : foreground.get();
            }
        };
    }
}
