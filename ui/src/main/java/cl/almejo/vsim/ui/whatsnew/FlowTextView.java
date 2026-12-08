package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.theme.ThemeColors;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * A text with its keys as keycaps, wrapped in a width, in the theme's colours read at paint time: the tip card's title
 * and text and the tutorial's page text. At least {@code minimumHeight} tall, so the buttons under it do not jump from
 * page to page.
 */
final class FlowTextView extends JComponent {

    private final Supplier<Font> font;
    private final IntSupplier width;
    private final Runnable heightDiffers;
    private FlowText flow = new FlowText(List.of());
    private int minimumHeight;
    /**
     * The height the text took when it was last painted, -1 before: on a scaled screen the painter may wrap a word
     * differently than the measure ahead of it, and then the view takes the painted height.
     */
    private int paintedHeight = -1;

    /**
     * @param font          the text's font, read at every use (the interface size changes live)
     * @param width         the width the text wraps in, read at every use
     * @param heightDiffers runs, later, when the painted text took another height than the view has
     */
    FlowTextView(Supplier<Font> font, IntSupplier width, Runnable heightDiffers) {
        this.font = Objects.requireNonNull(font, "font");
        this.width = Objects.requireNonNull(width, "width");
        this.heightDiffers = Objects.requireNonNull(heightDiffers, "heightDiffers");
    }

    void show(FlowText shown) {
        flow = Objects.requireNonNull(shown, "shown");
        paintedHeight = -1;
        revalidate();
        repaint();
    }

    FlowText flow() {
        return flow;
    }

    /** The height {@code candidate} takes in this view's width and font. */
    int heightOf(FlowText candidate) {
        return candidate.height(this, font.get(), width.getAsInt());
    }

    void setMinimumHeight(int minimumHeight) {
        this.minimumHeight = minimumHeight;
        revalidate();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(width.getAsInt(),
                Math.max(minimumHeight, paintedHeight >= 0 ? paintedHeight : heightOf(flow)));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        try {
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Color ink = TipPicture.inkColour();
            int bottom = flow.paintOutlined(painter, font.get(), 0, 0, getWidth(), ink, ThemeColors.accent(), ink);
            if (Math.max(minimumHeight, bottom) != getHeight()) {
                paintedHeight = bottom;
                SwingUtilities.invokeLater(heightDiffers);
            }
        } finally {
            painter.dispose();
        }
    }
}
