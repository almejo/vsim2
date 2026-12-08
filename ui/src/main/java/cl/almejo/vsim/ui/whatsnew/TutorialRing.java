package cl.almejo.vsim.ui.whatsnew;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * The orange ring(s) «Muéstrame dónde» draws over the window around the page's target, in the layered pane that holds
 * the window's contents. It has no mouse listeners, so every click passes through to what is under it. {@link
 * TutorialTargets} moves and lights it.
 */
final class TutorialRing extends JComponent {

    /** The orange of the rings, here and in the tutorial's pictures: a signal colour, the same in both themes. */
    static final Color ORANGE = new Color(0xE88A0C);
    /** The dark brown edge on both sides of the orange: a signal colour too, the same on every canvas. */
    static final Color EDGE = new Color(0x3A2000);
    /** How wide each edge is, as a share of the orange's width. */
    private static final float EDGE_SHARE = 0.5f;
    private static final int PADDING = 4;
    private static final int CORNER = 12;
    private static final int STROKE = 3;

    private List<Rectangle> rings = List.of();
    private boolean lit;

    TutorialRing() {
        setOpaque(false);
    }

    /** The rings (around the targets, in this component's coordinates, before the padding) and whether they show. */
    void show(List<Rectangle> shownRings, boolean shownLit) {
        this.rings = List.copyOf(shownRings);
        this.lit = shownLit;
        repaint();
    }

    boolean isLit() {
        return lit;
    }

    /** The rectangles the rings go around, padded as they are painted. */
    List<Rectangle> rings() {
        int padding = UIScale.scale(PADDING);
        return rings.stream().map(ring -> {
            Rectangle padded = new Rectangle(ring);
            padded.grow(padding, padding);
            return padded;
        }).toList();
    }

    /**
     * Paints one ring along {@code shape}, {@code width} wide: the live ring's and the tutorial pictures' look. The
     * orange alone is under 3:1 on light canvases (2.45 on LIGHT, 1.38 on CLASSIC), so a thin dark edge runs along both
     * sides of it: the edge stands out on light canvases and the orange on dark ones (the user, 2026-11-30).
     */
    static void paintRing(Graphics2D painter, Shape shape, float width) {
        painter.setColor(EDGE);
        painter.setStroke(new BasicStroke(width + 2 * width * EDGE_SHARE));
        painter.draw(shape);
        painter.setColor(ORANGE);
        painter.setStroke(new BasicStroke(width));
        painter.draw(shape);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (!lit) {
            return;
        }
        Graphics2D painter = (Graphics2D) graphics.create();
        try {
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            float corner = UIScale.scale(CORNER);
            for (Rectangle ring : rings()) {
                paintRing(painter, new RoundRectangle2D.Float(ring.x, ring.y, ring.width, ring.height, corner, corner),
                        UIScale.scale((float) STROKE));
            }
        } finally {
            painter.dispose();
        }
    }
}
