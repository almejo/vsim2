package cl.almejo.vsim.ui.theme;

/** A tooltip of plain text that wraps into a small paragraph, instead of one line as wide as the screen. */
public final class WrappedToolTip {

    /** Width of the paragraph, in pixels. */
    private static final int WIDTH = 260;

    private WrappedToolTip() {
    }

    /** {@code text} ready for {@code setToolTipText}; what looks like a tag («A<B») stays text. */
    public static String of(String text) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        return "<html><body style='width:" + WIDTH + "px'>" + escaped + "</body></html>";
    }
}
