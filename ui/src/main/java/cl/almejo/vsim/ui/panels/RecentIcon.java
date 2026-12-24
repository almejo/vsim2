package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.ui.paint.VectorIcon;

import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/**
 * The clock of the «Recientes» heading, drawn as a vector shape in the theme's text colour (the selection's text
 * colour on a selected row), read at paint time, never cached.
 */
final class RecentIcon extends VectorIcon {

    private static final int SIZE = 18;
    private static final double RADIUS = 6.5;
    private static final double HOUR_HAND = 3.2;
    private static final double MINUTE_HAND = 4.5;
    private static final float STROKE_WIDTH = 1.4f;

    private final boolean onSelection;

    RecentIcon(boolean onSelection) {
        super(SIZE, SIZE);
        this.onSelection = onSelection;
    }

    @Override
    protected void paintDrawing(Component owner, Graphics2D graphics) {
        Color themed = UIManager.getColor(onSelection ? "Tree.selectionForeground" : "Label.foreground");
        graphics.setColor(themed != null ? themed : owner.getForeground());
        graphics.setStroke(new BasicStroke(STROKE_WIDTH, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double centerX = SIZE / 2.0;
        double centerY = SIZE / 2.0;
        graphics.draw(new Ellipse2D.Double(centerX - RADIUS, centerY - RADIUS, 2 * RADIUS, 2 * RADIUS));
        Path2D hands = new Path2D.Double();
        hands.moveTo(centerX, centerY - MINUTE_HAND);
        hands.lineTo(centerX, centerY);
        hands.lineTo(centerX + HOUR_HAND, centerY);
        graphics.draw(hands);
    }
}
