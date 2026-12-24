package cl.almejo.vsim.ui.window.tabs;

import cl.almejo.vsim.ui.background.CircuitState;
import cl.almejo.vsim.ui.paint.VectorIcon;
import cl.almejo.vsim.ui.theme.ReadableColors;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.Objects;

/**
 * What a circuit's simulation does, in the place of its tab's icon (mockup 2026-12-24, variant A): ▶ green while it
 * runs, ⏸ filled in orange when it was paused, ⏸ hollow and grey when it stands still only because nobody sees it. The
 * shapes alone tell the three apart. The colours are chosen for the theme at every paint.
 */
final class RunStateIcon extends VectorIcon {

    /** The side of the square the shapes are drawn in; the icon scales them to its size. */
    private static final double DRAWN_SIDE = 14;

    private final CircuitState state;

    RunStateIcon(CircuitState state, int size) {
        super(size, DRAWN_SIDE, false);
        this.state = Objects.requireNonNull(state, "state");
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
    protected void paintDrawing(Component owner, Graphics2D canvas) {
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
    }

    private static Path2D triangle() {
        Path2D triangle = new Path2D.Double();
        triangle.moveTo(3, 1.5);
        triangle.lineTo(3, 12.5);
        triangle.lineTo(12.5, 7);
        triangle.closePath();
        return triangle;
    }
}
