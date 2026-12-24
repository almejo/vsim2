package cl.almejo.vsim.ui.window.tabs;

import cl.almejo.vsim.ui.background.CircuitState;
import cl.almejo.vsim.ui.theme.ReadableColors;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.Objects;

/**
 * What a circuit's simulation does, in the place of its tab's icon (mockup 2026-12-24, variant A): ▶ green while it
 * runs, ⏸ filled in orange when it was paused, ⏸ hollow and grey when it stands still only because nobody sees it. The
 * shapes alone tell the three apart. The colours are chosen for the theme at every paint.
 */
final class RunStateIcon implements Icon {

    /** The side of the square the shapes are drawn in; the icon scales them to its size. */
    private static final double DRAWN_SIDE = 14;

    private final CircuitState state;
    private final int size;

    RunStateIcon(CircuitState state, int size) {
        this.state = Objects.requireNonNull(state, "state");
        this.size = size;
    }

    static Color colorOf(CircuitState state) {
        boolean dark = ReadableColors.dark();
        return switch (state) {
            case RUNNING -> dark ? new Color(0x5FD08A) : new Color(0x197A3E);
            case PAUSED -> dark ? new Color(0xF0AC55) : new Color(0xA85A00);
            case HELD -> dark ? new Color(0x9A9FAB) : new Color(0x6B7080);
        };
    }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            canvas.translate(x, y);
            canvas.scale(size / DRAWN_SIDE, size / DRAWN_SIDE);
            canvas.setColor(colorOf(state));
            switch (state) {
                case RUNNING -> canvas.fill(triangle());
                case PAUSED -> {
                    canvas.fill(new Rectangle2D.Double(3, 2, 3, 10));
                    canvas.fill(new Rectangle2D.Double(8, 2, 3, 10));
                }
                case HELD -> {
                    canvas.setStroke(new BasicStroke(1.1f));
                    canvas.draw(new Rectangle2D.Double(3.6, 2.6, 2, 8.8));
                    canvas.draw(new Rectangle2D.Double(8.4, 2.6, 2, 8.8));
                }
            }
        } finally {
            canvas.dispose();
        }
    }

    private static Path2D triangle() {
        Path2D triangle = new Path2D.Double();
        triangle.moveTo(3, 1.5);
        triangle.lineTo(3, 12.5);
        triangle.lineTo(12.5, 7);
        triangle.closePath();
        return triangle;
    }

    @Override
    public int getIconWidth() {
        return size;
    }

    @Override
    public int getIconHeight() {
        return size;
    }
}
