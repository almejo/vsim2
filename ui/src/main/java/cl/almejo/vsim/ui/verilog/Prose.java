package cl.almejo.vsim.ui.verilog;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JTextArea;

/** The paragraph of the Verilog import's windows: one way to make it and one width, following the interface size. */
final class Prose {

    /** The width of a paragraph at 100 %, in pixels. */
    static final int UNSCALED_WIDTH = 400;

    private Prose() {
    }

    /** The MigLayout constraint that fixes a paragraph's width at the current interface size. */
    static String width() {
        return "w " + UIScale.scale(UNSCALED_WIDTH) + "!";
    }

    /** A paragraph: read-only, wrapped at words, on the panel's own background. */
    static JTextArea block(String text) {
        JTextArea area = new JTextArea(text);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        return area;
    }
}
