package cl.almejo.vsim.ui.paint;

import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;

/** The filled triangle at the end of an arrow, shared by the state machine's diagram and its face on the canvas. */
public final class ArrowHead {

    private ArrowHead() {
    }

    /**
     * Fills a triangle whose point is {@code tip}, pointing away from {@code from}, {@code length} long and
     * {@code 2 * halfWidth} wide at its base; nothing when the two points are the same.
     */
    public static void fill(Graphics2D graphics, Point2D from, Point2D tip, double length, double halfWidth) {
        double distance = from.distance(tip);
        if (distance == 0) {
            return;
        }
        double unitX = (tip.getX() - from.getX()) / distance;
        double unitY = (tip.getY() - from.getY()) / distance;
        double baseX = tip.getX() - unitX * length;
        double baseY = tip.getY() - unitY * length;
        Path2D head = new Path2D.Double();
        head.moveTo(tip.getX(), tip.getY());
        head.lineTo(baseX - unitY * halfWidth, baseY + unitX * halfWidth);
        head.lineTo(baseX + unitY * halfWidth, baseY - unitX * halfWidth);
        head.closePath();
        graphics.fill(head);
    }
}
