package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.i18n.Messages;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * The map's frame (mockup «minimapa»): the rounded panel, the «Mapa» bar with ⤢ and «–» at its right end, and the
 * collapsed button with a small map glyph. Where the bar's two buttons are, and how all of it is painted; colours and
 * the font come from FlatLaf at paint time.
 */
final class MapChrome {

    private static final int CORNER_RADIUS = 8;
    private static final int TITLE_INSET = 8;
    private static final float BORDER_WIDTH = 1f;
    private static final float GLYPH_WIDTH = 1.5f;
    /* The glyphs take this share of their button: big enough to aim at, clear of the button's edge. */
    private static final double GLYPH_SHARE = 0.3;

    private MapChrome() {
    }

    /** «–» at the right end of {@code bar}: a square as high as the bar. */
    static Rectangle collapseButton(Rectangle bar) {
        return new Rectangle(bar.x + bar.width - bar.height, bar.y, bar.height, bar.height);
    }

    /** ⤢ just left of «–». */
    static Rectangle sizeButton(Rectangle bar) {
        return new Rectangle(bar.x + bar.width - 2 * bar.height, bar.y, bar.height, bar.height);
    }

    /** The panel's background and its bar, behind the picture. */
    static void paintPanel(Graphics2D graphics, Rectangle map, Rectangle bar) {
        Graphics2D smooth = smooth(graphics);
        try {
            smooth.setColor(color("Panel.background", Color.WHITE));
            smooth.fill(outline(map));
            Font font = UIManager.getFont("Label.font");
            if (font != null) {
                smooth.setFont(font);
            }
            smooth.setColor(color("Label.foreground", Color.BLACK));
            FontMetrics metrics = smooth.getFontMetrics();
            int baseline = bar.y + (bar.height + metrics.getAscent() - metrics.getDescent()) / 2;
            smooth.drawString(Messages.text("minimap.title"), bar.x + UIScale.scale(TITLE_INSET), baseline);
            smooth.setStroke(new BasicStroke(UIScale.scale(GLYPH_WIDTH)));
            smooth.draw(sizeGlyph(sizeButton(bar)));
            smooth.draw(collapseGlyph(collapseButton(bar)));
        } finally {
            smooth.dispose();
        }
    }

    /** The panel's border over the picture's edge; in the focus colour while the pointer is over the map. */
    static void paintBorder(Graphics2D graphics, Rectangle map, boolean hovered) {
        Graphics2D smooth = smooth(graphics);
        try {
            smooth.setColor(hovered ? color("Component.focusColor", Color.BLUE)
                    : color("Component.borderColor", Color.GRAY));
            smooth.setStroke(new BasicStroke(UIScale.scale(BORDER_WIDTH)));
            smooth.draw(outline(map));
        } finally {
            smooth.dispose();
        }
    }

    /** The collapsed map: a rounded button with a map glyph (a frame and its view box). */
    static void paintButton(Graphics2D graphics, Rectangle button, boolean hovered) {
        Graphics2D smooth = smooth(graphics);
        try {
            smooth.setColor(color("Panel.background", Color.WHITE));
            smooth.fill(outline(button));
            smooth.setColor(color("Label.foreground", Color.BLACK));
            smooth.setStroke(new BasicStroke(UIScale.scale(GLYPH_WIDTH)));
            double side = button.width * GLYPH_SHARE;
            double centerX = button.getCenterX();
            double centerY = button.getCenterY();
            smooth.draw(new RoundRectangle2D.Double(centerX - side, centerY - side * 0.75, 2 * side, 1.5 * side,
                    side / 3, side / 3));
            smooth.draw(new RoundRectangle2D.Double(centerX, centerY - side * 0.15, side * 0.6, side * 0.45,
                    side / 6, side / 6));
        } finally {
            smooth.dispose();
        }
        paintBorder(graphics, button, hovered);
    }

    /** The rounded outline of the panel or the button; the picture is clipped to it so it keeps the corners. */
    static Shape outline(Rectangle area) {
        return new RoundRectangle2D.Double(area.x + 0.5, area.y + 0.5, area.width - 1.0, area.height - 1.0,
                UIScale.scale(CORNER_RADIUS), UIScale.scale(CORNER_RADIUS));
    }

    /** ⤢: a diagonal with an arrow head at each end. */
    private static Shape sizeGlyph(Rectangle button) {
        double reach = button.width * GLYPH_SHARE;
        double head = reach * 0.6;
        double left = button.getCenterX() - reach;
        double bottom = button.getCenterY() + reach;
        double right = button.getCenterX() + reach;
        double top = button.getCenterY() - reach;
        Path2D glyph = new Path2D.Double();
        glyph.append(new Line2D.Double(left, bottom, right, top), false);
        glyph.append(new Line2D.Double(right - head, top, right, top), false);
        glyph.append(new Line2D.Double(right, top, right, top + head), false);
        glyph.append(new Line2D.Double(left, bottom - head, left, bottom), false);
        glyph.append(new Line2D.Double(left, bottom, left + head, bottom), false);
        return glyph;
    }

    /** «–»: a short line across the middle. */
    private static Shape collapseGlyph(Rectangle button) {
        double reach = button.width * GLYPH_SHARE;
        return new Line2D.Double(button.getCenterX() - reach, button.getCenterY(), button.getCenterX() + reach,
                button.getCenterY());
    }

    private static Color color(String key, Color fallback) {
        Color color = UIManager.getColor(key);
        return color == null ? fallback : color;
    }

    private static Graphics2D smooth(Graphics2D graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return copy;
    }
}
