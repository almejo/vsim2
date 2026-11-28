package cl.almejo.vsim.ui.whatsnew;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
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

    @Override
    protected void paintComponent(Graphics graphics) {
        if (!lit) {
            return;
        }
        Graphics2D painter = (Graphics2D) graphics.create();
        try {
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            painter.setColor(ORANGE);
            painter.setStroke(new BasicStroke(UIScale.scale((float) STROKE)));
            float corner = UIScale.scale(CORNER);
            for (Rectangle ring : rings()) {
                painter.draw(new RoundRectangle2D.Float(ring.x, ring.y, ring.width, ring.height, corner, corner));
            }
        } finally {
            painter.dispose();
        }
    }
}
