package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.panels.CardLook;
import cl.almejo.vsim.ui.theme.ThemeColors;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Objects;

/**
 * A text with its keys as keycaps, wrapped in a fixed width (the tutorial's page text), in the theme's colours read at
 * paint time. At least {@code minimumHeight} tall, so a window does not jump from page to page.
 */
final class FlowTextView extends JComponent {

    private final int width;
    private FlowText flow = new FlowText(List.of());
    private int minimumHeight;

    FlowTextView(int width) {
        this.width = width;
    }

    void show(FlowText shown) {
        flow = Objects.requireNonNull(shown, "shown");
        revalidate();
        repaint();
    }

    FlowText flow() {
        return flow;
    }

    /** The height {@code candidate} takes in this view's width and font. */
    int heightOf(FlowText candidate) {
        return candidate.height(this, font(), width);
    }

    void setMinimumHeight(int minimumHeight) {
        this.minimumHeight = minimumHeight;
        revalidate();
    }

    private static Font font() {
        return CardLook.textFont();
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(width, Math.max(minimumHeight, heightOf(flow)));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        try {
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Color ink = TipPicture.inkColour();
            flow.paintOutlined(painter, font(), 0, 0, getWidth(), ink, ThemeColors.accent(), ink);
        } finally {
            painter.dispose();
        }
    }
}
