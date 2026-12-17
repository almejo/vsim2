package cl.almejo.vsim.ui.theme;

import java.util.regex.Pattern;

/** A tooltip of plain text that wraps into a small paragraph, instead of one line as wide as the screen. */
public final class WrappedToolTip {

    /** Width of the paragraph, in pixels. */
    private static final int WIDTH = 260;

    /** The longest text {@link #ofLong} leaves in one line, in characters. */
    private static final int LONGEST_LINE = 80;

    /** A run of characters without a space that already fills a line, with more of it to come. */
    private static final Pattern WORD_FILLING_A_LINE = Pattern.compile("\\S{30}(?=\\S)");

    private WrappedToolTip() {
    }

    /**
     * {@code text} as it is while it is short enough for one line (null too), else wrapped as {@link #of} does. A
     * word too long for the paragraph (a name somebody wrote without spaces) is broken too, where {@link #of} lets it
     * widen the tooltip.
     */
    public static String ofLong(String text) {
        return text == null || text.length() <= LONGEST_LINE ? text
                : of(WORD_FILLING_A_LINE.matcher(text).replaceAll("$0\n")).replace("\n", "<br>");
    }

    /** {@code text} ready for {@code setToolTipText}; what looks like a tag («A<B») stays text. */
    public static String of(String text) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html><body style='width:" + WIDTH + "px'>" + escaped + "</body></html>";
    }
}
