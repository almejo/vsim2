package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.ui.theme.ReadableColors;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The buttons |◀ ⏸ ▶ ▶| of any CPU part's face, in the row its painter gives ({@link CpuButtonsPainter}): their
 * drawing and their hit test. The lit one takes the scheme's selection colour and an off one is dimmed; colours are
 * read from the scheme each time they are painted.
 */
public final class CpuButtonsFace {

    /** A button, in the order of the row: an instruction back, pause, play and an instruction on. */
    public enum Control { BACK, PAUSE, PLAY, NEXT }

    /** What the buttons show: the one that is lit, if any, and the ones that are off. */
    public record Look(Optional<Control> lit, Set<Control> off) {

        /** None lit and none off: what exports, printing and the palette draw. */
        public static final Look NONE = new Look(Optional.empty(), Set.of());

        /** Keeps its own copy of {@code off}. */
        public Look {
            off = Set.copyOf(off);
        }
    }

    /** Under this height on screen, in pixels, the buttons are too small to click. */
    private static final double CLICKABLE_HEIGHT = 10;
    private static final double GAP = 4;
    private static final double ARC = 6;
    /** The icons' height and width, as a share of the row's height. */
    private static final double ICON_SHARE = 0.5;
    private static final double BAR_SHARE = 0.18;
    private static final double PAUSE_BAR_SHARE = 0.3;
    private static final int OUTLINE_ALPHA = 80;
    private static final int OFF_OUTLINE_ALPHA = 40;
    private static final int OFF_ICON_ALPHA = 80;
    private static final BasicStroke OUTLINE = new BasicStroke(1f);

    private CpuButtonsFace() {
    }

    /** Whether the resolved {@code parameters} of a CPU part show the buttons («Mostrar botones»). */
    static boolean shown(Map<String, Object> parameters) {
        return Boolean.TRUE.equals(parameters.get(CpuButtonsParameter.NAME));
    }

    /** Draws the four buttons in {@code row}, showing {@code look}. */
    static void paint(Graphics2D graphics, Rectangle2D row, Look look, ColorScheme scheme) {
        for (Control control : Control.values()) {
            button(graphics, boxOf(row, control), control, look, scheme);
        }
    }

    /** Where {@code control} is in {@code row}: four boxes of the same width with a gap between them. */
    static Rectangle2D boxOf(Rectangle2D row, Control control) {
        int count = Control.values().length;
        double width = (row.getWidth() - GAP * (count - 1)) / count;
        return new Rectangle2D.Double(row.getX() + control.ordinal() * (width + GAP), row.getY(), width,
                row.getHeight());
    }

    /**
     * The button of {@code row} under {@code facePoint}, off ones included; empty between buttons, outside them, and
     * when the row is under {@value #CLICKABLE_HEIGHT} pixels high on screen ({@code screenScale} screen pixels per
     * face pixel).
     */
    public static Optional<Control> controlAt(Rectangle2D row, Point2D facePoint, double screenScale) {
        if (row.getHeight() * screenScale < CLICKABLE_HEIGHT) {
            return Optional.empty();
        }
        for (Control control : Control.values()) {
            if (boxOf(row, control).contains(facePoint)) {
                return Optional.of(control);
            }
        }
        return Optional.empty();
    }

    private static void button(Graphics2D graphics, Rectangle2D box, Control control, Look look, ColorScheme scheme) {
        boolean off = look.off().contains(control);
        boolean lit = !off && look.lit().equals(Optional.of(control));
        RoundRectangle2D shape = new RoundRectangle2D.Double(box.getX(), box.getY(), box.getWidth(), box.getHeight(),
                ARC, ARC);
        graphics.setColor(lit ? scheme.selection() : scheme.background());
        graphics.fill(shape);
        graphics.setColor(lit ? scheme.selection()
                : PainterSupport.withAlpha(scheme.text(), off ? OFF_OUTLINE_ALPHA : OUTLINE_ALPHA));
        graphics.setStroke(OUTLINE);
        graphics.draw(shape);
        graphics.setColor(iconColor(lit, off, scheme));
        graphics.fill(icon(control, box));
    }

    private static Color iconColor(boolean lit, boolean off, ColorScheme scheme) {
        if (off) {
            return PainterSupport.withAlpha(scheme.text(), OFF_ICON_ALPHA);
        }
        return lit ? ReadableColors.readableOn(scheme.background(), scheme.selection()) : scheme.text();
    }

    /** The arrows are shapes, not characters, so they look the same with every font. */
    private static Path2D icon(Control control, Rectangle2D box) {
        double size = box.getHeight() * ICON_SHARE;
        double left = box.getCenterX() - size / 2;
        double top = box.getCenterY() - size / 2;
        double bar = size * BAR_SHARE;
        Path2D icon = new Path2D.Double();
        switch (control) {
            case BACK -> {
                icon.append(new Rectangle2D.Double(left, top, bar, size), false);
                triangle(icon, left + size, left + bar, top, size);
            }
            case PAUSE -> {
                double pause = size * PAUSE_BAR_SHARE;
                icon.append(new Rectangle2D.Double(left + bar / 2, top, pause, size), false);
                icon.append(new Rectangle2D.Double(left + size - bar / 2 - pause, top, pause, size), false);
            }
            case PLAY -> triangle(icon, left, left + size, top, size);
            case NEXT -> {
                triangle(icon, left, left + size - bar, top, size);
                icon.append(new Rectangle2D.Double(left + size - bar, top, bar, size), false);
            }
        }
        return icon;
    }

    /** A triangle with its flat side at {@code base} and its point at {@code tip}. */
    private static void triangle(Path2D icon, double base, double tip, double top, double height) {
        icon.moveTo(base, top);
        icon.lineTo(tip, top + height / 2);
        icon.lineTo(base, top + height);
        icon.closePath();
    }
}
