package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.paint.WordWrap;
import cl.almejo.vsim.ui.theme.ReadableColors;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * A small rounded dark label shown for a while over the canvas area of a view, at the top or bottom centre
 * («Ventana copiada al portapapeles», «Modo presentación · Esc o F11 para salir…»). It lives in the window's layered
 * pane so nothing under it moves, fades in and out unless animations are off, and takes itself away. At most one is
 * shown over an area: a new one replaces the one still there.
 */
public final class CanvasNotice extends JComponent {

    /** Where over the area the notice sits, horizontally centred. */
    public enum Position { TOP, BOTTOM }

    private static final int MARGIN = 16;
    private static final int PADDING_X = 16;
    private static final int PADDING_Y = 8;
    private static final int CORNER = CardLook.CORNER;
    private static final int GAP = 6;
    /** Chips are for projectors and videos: the UI font times this, and the paddings and distances with it. */
    private static final float CHIP_SCALE = 1.8f;
    private static final String SEPARATOR = " · ";
    private static final AtomicInteger STACKED_COUNTER = new AtomicInteger();
    private static final long FADE_MILLISECONDS = 180;
    private static final int BACKGROUND_ALPHA = 224;
    /** What the edge of a control needs against what is behind it (conventions.md §7). */
    private static final double OUTLINE_CONTRAST = ReadableColors.MINIMUM_GRAPHIC_CONTRAST;
    private static final String SHOWN_PROPERTY = "vsim.canvasNotice";

    private final String text;
    private final JComponent over;
    private final Position position;
    private final Chip chip;
    private final float scale;
    /** The text broken into lines that fit the area ({@link #fitTo}); one line when it fits. */
    private List<String> lines;
    private float opacity;
    private int level;
    private String slot = SHOWN_PROPERTY;
    private Runnable gone;
    private JLayeredPane layers;
    private Runnable hider = () -> {
    };

    private CanvasNotice(JComponent over, String text, Position position, Chip chip) {
        this.over = over;
        this.text = text;
        this.position = position;
        this.chip = chip;
        this.scale = chip == null ? 1f : CHIP_SCALE;
        setOpaque(false);
        setFocusable(false); // a notice is only read: the keyboard stays where it was
        setFont(chip == null ? over.getFont() : over.getFont().deriveFont(over.getFont().getSize2D() * scale));
        FontMetrics metrics = getFontMetrics(getFont());
        if (chip == null) {
            lines = List.of(text);
            setSize(metrics.stringWidth(text) + 2 * scaled(PADDING_X), metrics.getHeight() + 2 * scaled(PADDING_Y));
        } else {
            setSize(chipWidth(), chipHeight());
        }
    }

    /**
     * What a chip says: the keys of a shortcut (each drawn as a keycap, a «+» between them when {@code plusBetween})
     * and the name of the action after « · ». No keys: the name alone.
     */
    record Chip(List<String> keys, boolean plusBetween, String name) {
    }

    /** {@code value} pixels at the interface size (75–200 %), and for a chip times its scale. */
    private int scaled(int value) {
        return Math.round(UIScale.scale(value * scale));
    }

    private int chipHeight() {
        return Keycaps.height(this, getFont(), scale) + 2 * scaled(PADDING_Y);
    }

    private int dotWidth() {
        return getFontMetrics(getFont()).stringWidth(SEPARATOR) + scaled(6);
    }

    private int chipWidth() {
        int width = 2 * scaled(PADDING_X) + Keycaps.width(this, getFont(), scale, chip.keys(), chip.plusBetween());
        if (!chip.keys().isEmpty()) {
            width += dotWidth();
        }
        return width + getFontMetrics(getFont()).stringWidth(chip.name());
    }

    /**
     * Like the full overload, with the system clock and fading as {@link Animations} says for {@code preferences} at
     * every frame (animations turned off meanwhile show it whole at once).
     */
    public static Runnable show(JComponent over, String text, Position position, Duration duration,
                                FrameTicker ticker, AppPreferences preferences) {
        return show(over, text, position, duration, ticker, System::currentTimeMillis,
                () -> Animations.enabled(preferences));
    }

    /**
     * Shows {@code text} over {@code over} for {@code duration}, driven by {@code ticker} (one frame repositions and
     * fades it; the frame past the duration removes it and stops the ticker).
     *
     * @param nowMillis the clock the frames read (a fake one in tests)
     * @param fade      false: it appears and disappears at once
     * @return what removes it before its time; harmless when it is already gone
     */
    public static Runnable show(JComponent over, String text, Position position, Duration duration,
                                FrameTicker ticker, LongSupplier nowMillis, boolean fade) {
        return show(over, text, position, duration, ticker, nowMillis, () -> fade);
    }

    /**
     * Like {@link #show(JComponent, String, Position, Duration, FrameTicker, LongSupplier, boolean)}, asking
     * {@code fade} at every frame: false (animations turned off) shows it whole from that frame on.
     */
    public static Runnable show(JComponent over, String text, Position position, Duration duration,
                                FrameTicker ticker, LongSupplier nowMillis, BooleanSupplier fade) {
        CanvasNotice notice = create(over, text, position, duration, new Frames(ticker, nowMillis, fade),
                SHOWN_PROPERTY, null, null);
        return notice == null ? () -> {
        } : notice::takeAway;
    }

    /**
     * Like {@link #show(JComponent, String, Position, Duration, FrameTicker, LongSupplier, boolean)}, but one of
     * several notices over the same area ({@link CanvasNoticeStack}): it replaces nothing, sits {@code level}
     * notices away from the edge (see {@link #setLevel}) and tells {@code gone} when it is taken away.
     *
     * @return the notice, or null when {@code over} is not in a window
     */
    static CanvasNotice showStacked(JComponent over, String text, Position position, Duration duration, Frames frames,
                                    Runnable gone, Chip chip) {
        return create(over, text, position, duration, frames,
                SHOWN_PROPERTY + "#" + STACKED_COUNTER.incrementAndGet(), gone, chip);
    }

    /** What drives a notice's frames: the ticker, the clock they read and whether the notice fades. */
    record Frames(FrameTicker ticker, LongSupplier nowMillis, BooleanSupplier fade) {
    }

    private static CanvasNotice create(JComponent over, String text, Position position, Duration duration,
                                       Frames frames, String slot, Runnable gone, Chip chip) {
        FrameTicker ticker = frames.ticker();
        LongSupplier nowMillis = frames.nowMillis();
        BooleanSupplier fade = frames.fade();
        Objects.requireNonNull(over, "over");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(position, "position");
        JRootPane rootPane = SwingUtilities.getRootPane(over);
        if (rootPane == null) {
            return null;
        }
        JLayeredPane layers = rootPane.getLayeredPane();
        replaceShownOver(over, slot);
        CanvasNotice notice = new CanvasNotice(over, text, position, chip);
        notice.opacity = fade.getAsBoolean() ? 0f : 1f;
        notice.slot = slot;
        notice.gone = gone;
        notice.layers = layers;
        over.putClientProperty(slot, notice);
        layers.add(notice, JLayeredPane.POPUP_LAYER);
        long start = nowMillis.getAsLong();
        notice.hider = () -> notice.remove(layers, over, ticker);
        Runnable frame = () -> showFrame(notice, layers, start, duration, nowMillis, fade);
        notice.reposition(layers);
        ticker.start(frame);
        return notice;
    }

    private static void showFrame(CanvasNotice notice, JLayeredPane layers, long start, Duration duration,
                                  LongSupplier nowMillis, BooleanSupplier fade) {
        long elapsed = nowMillis.getAsLong() - start;
        if (elapsed >= duration.toMillis()) {
            notice.takeAway();
            return;
        }
        notice.opacity = fade.getAsBoolean() ? fadeAt(elapsed, duration.toMillis()) : 1f;
        notice.reposition(layers);
    }

    /** How opaque the notice is drawn now, 0 to 1 (it fades in and out). */
    float opacity() {
        return opacity;
    }

    /** Takes the notice away now (and stops its ticker); harmless when it is already gone. */
    void takeAway() {
        hider.run();
    }

    /** How many notices of the stack sit between this one and the edge (0: next to it). */
    void setLevel(int level) {
        this.level = level;
        if (layers != null) {
            reposition(layers);
        }
    }

    /** The text shown. */
    public String text() {
        return text;
    }

    /** A notice still in the slot goes, with its ticker (it would keep running for nothing otherwise). */
    private static void replaceShownOver(JComponent over, String slot) {
        if (over.getClientProperty(slot) instanceof CanvasNotice previous) {
            previous.takeAway();
        }
        over.putClientProperty(slot, null);
    }

    private static float fadeAt(long elapsed, long total) {
        long remaining = total - elapsed;
        long ramp = Math.min(elapsed, remaining);
        return Math.min(1f, Math.max(0f, (float) ramp / FADE_MILLISECONDS));
    }

    private void remove(JLayeredPane layers, JComponent area, FrameTicker ticker) {
        if (area.getClientProperty(slot) == this) {
            area.putClientProperty(slot, null);
            ticker.stop();
        }
        if (getParent() != null) {
            Rectangle bounds = getBounds();
            layers.remove(this);
            layers.repaint(bounds);
        }
        Runnable told = gone;
        gone = null;
        if (told != null) {
            told.run();
        }
    }

    private void reposition(JLayeredPane layers) {
        Rectangle area = new Rectangle(SwingUtilities.convertPoint(over, 0, 0, layers), over.getSize());
        fitTo(area.width);
        int horizontal = area.x + (area.width - getWidth()) / 2;
        int offset = level * (getHeight() + scaled(GAP));
        int vertical = position == Position.TOP ? area.y + scaled(MARGIN) + offset
                : area.y + area.height - getHeight() - scaled(MARGIN) - offset;
        setLocation(horizontal, vertical);
        repaint();
    }

    /**
     * A text notice wider than {@code areaWidth} (less its margins) breaks into lines at spaces, so it never runs past
     * the area's edges (a long text at a large interface size); a chip keeps its one line.
     */
    private void fitTo(int areaWidth) {
        if (chip != null) {
            return;
        }
        FontMetrics metrics = getFontMetrics(getFont());
        int available = areaWidth - 2 * scaled(MARGIN) - 2 * scaled(PADDING_X);
        lines = available <= 0 || metrics.stringWidth(text) <= available ? List.of(text)
                : wrap(text, metrics, available);
        int widest = lines.stream().mapToInt(metrics::stringWidth).max().orElse(0);
        setSize(widest + 2 * scaled(PADDING_X), lines.size() * metrics.getHeight() + 2 * scaled(PADDING_Y));
    }

    /** {@code text} cut at each single space (runs of spaces are kept) into lines at most {@code available} wide. */
    private static List<String> wrap(String text, FontMetrics metrics, int available) {
        return List.copyOf(WordWrap.lines(text.split(" "), metrics, available));
    }

    /** The lines the text shows in (one for a chip). */
    List<String> lines() {
        return chip == null ? lines : List.of(chip.name());
    }

    /**
     * The tooltip colours of the current theme (a light panel in the light themes, read at paint time), read at paint
     * time, translucent.
     */
    public static Color toastBackground() {
        Color base = UIManager.getColor("ToolTip.background");
        if (base == null) {
            base = Color.DARK_GRAY;
        }
        return new Color(base.getRed(), base.getGreen(), base.getBlue(), BACKGROUND_ALPHA);
    }

    /** The edge that sets the notice apart from a canvas of nearly its own colour (the light themes). */
    public static Color toastOutline() {
        Color background = toastBackground();
        return ReadableColors.readableOn(ReadableColors.mutedText(),
                new Color(background.getRGB()), OUTLINE_CONTRAST); // opaque
    }

    public static Color toastForeground() {
        Color foreground = UIManager.getColor("ToolTip.foreground");
        return foreground == null ? Color.WHITE : foreground;
    }

    @Override
    public Dimension getPreferredSize() {
        return getSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D painter = (Graphics2D) graphics.create();
        try {
            painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            painter.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            painter.setComposite(AlphaComposite.SrcOver.derive(opacity));
            painter.setColor(toastBackground());
            painter.fillRoundRect(0, 0, getWidth(), getHeight(), scaled(CORNER), scaled(CORNER));
            painter.setColor(toastOutline());
            painter.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, scaled(CORNER), scaled(CORNER));
            painter.setColor(toastForeground());
            painter.setFont(getFont());
            if (chip == null) {
                FontMetrics metrics = painter.getFontMetrics();
                for (int index = 0; index < lines.size(); index++) {
                    painter.drawString(lines.get(index), scaled(PADDING_X),
                            scaled(PADDING_Y) + metrics.getAscent() + index * metrics.getHeight());
                }
            } else {
                paintChip(painter);
            }
        } finally {
            painter.dispose();
        }
    }

    /** The keycaps ({@link Keycaps}), « · » and the name. */
    private void paintChip(Graphics2D painter) {
        FontMetrics regular = painter.getFontMetrics(getFont());
        Color foreground = toastForeground();
        int baseline = (getHeight() - regular.getHeight()) / 2 + regular.getAscent();
        int capTop = (getHeight() - Keycaps.height(this, getFont(), scale)) / 2;
        int x = Keycaps.paint(painter, getFont(), scale, chip.keys(), chip.plusBetween(), scaled(PADDING_X), capTop,
                foreground);
        painter.setFont(getFont());
        painter.setColor(foreground);
        if (!chip.keys().isEmpty()) {
            painter.drawString(SEPARATOR, x + scaled(3), baseline);
            x += dotWidth();
        }
        painter.drawString(chip.name(), x, baseline);
    }
}
