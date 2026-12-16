package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.core.machine.StateColor;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.Trace;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import cl.almejo.vsim.ui.canvas.BusValueText;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;

import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.LongFunction;

/**
 * Draws the rows of a waveform panel with the time diagram's conventions: one bit as high and low lines joined by
 * edges, Z as a dashed middle line, a conflict as a red band; a bus as a hexagon-ended band per stable value with its
 * hex text when it fits; a gap (the net disappeared) and the time before a truncated history hatched. Nothing is
 * drawn after the current time or before a channel's first event. Lines sit on pixel centers, so an edge at time t
 * covers pixel column {@code floor(axis.xOf(t))}.
 */
public final class WaveformPainter {

    private static final int ROW_HEIGHT = 28;
    /** The font size the pixel constants of the panel were drawn for (FlatLaf's default). */
    private static final float REFERENCE_FONT_SIZE = 13f;
    /** From the row top to the high level, and from the low level to the row bottom. */
    static final int LEVEL_MARGIN = 6;
    static final double BUS_SLANT = 3;
    private static final float BUS_TEXT_SIZE = 11f;
    private static final String ELLIPSIS = "…";
    /** The text of a band keeps this many pixels from the slants on each side. */
    private static final double TEXT_MARGIN = BUS_SLANT + 1;
    private static final double HATCH_SPACING = 6;
    private static final BasicStroke LINE = new BasicStroke(1f);
    /** How opaque the veil over the future after a rewind is (0..255): the trace stays visible beneath it. */
    private static final int FUTURE_VEIL_ALPHA = 150;
    /** Width of the line of «now», in unscaled pixels. */
    private static final int NOW_WIDTH = 2;
    /** The soft band along the line when the pointer is on its handle: 10 px, 28 % of its colour. */
    private static final int BAND_WIDTH = 10;
    private static final int BAND_ALPHA = 72;
    /** The veil and the hatch over what was recorded before the history's oldest instant. */
    private static final int VEIL_ALPHA = 176;
    private static final int HISTORY_HATCH_ALPHA = 70;
    private static final int HISTORY_HATCH_SPACING = 9;
    private static final BasicStroke HIGH_IMPEDANCE = new BasicStroke(1f, BasicStroke.CAP_BUTT,
            BasicStroke.JOIN_MITER, 10f, new float[]{3f, 3f}, 0f);

    /** {@code pixels} (drawn for the reference font) grown with the interface font, read at layout and paint time. */
    static int scaled(int pixels) {
        Font font = UIManager.getFont("Label.font");
        float size = font == null ? REFERENCE_FONT_SIZE : font.getSize2D();
        return Math.round(pixels * size / REFERENCE_FONT_SIZE);
    }

    /** The height of one channel row at the current interface size. */
    public static int rowHeight() {
        return scaled(ROW_HEIGHT);
    }

    /** The size of the bus value text: relative to the interface font, a little smaller. */
    static float busTextSize() {
        Font font = UIManager.getFont("Label.font");
        float size = font == null ? REFERENCE_FONT_SIZE : font.getSize2D();
        return size * BUS_TEXT_SIZE / REFERENCE_FONT_SIZE;
    }

    /** What a stretch of a row shows. */
    enum Level { LOW, HIGH, HIGH_IMPEDANCE, CONFLICT, BUS, GAP }

    private WaveformPainter() {
    }

    public static void paint(Graphics2D graphics, WaveformSnapshot snapshot, List<String> channelIds, TimeAxis axis,
                             int width, ColorScheme scheme) {
        paint(graphics, snapshot, channelIds, axis, width, scheme, Map.of());
    }

    /** As above; {@code formats} gives a channel id its bus format ({@link Probe#FORMAT_HEX} when absent). */
    public static void paint(Graphics2D graphics, WaveformSnapshot snapshot, List<String> channelIds, TimeAxis axis,
                             int width, ColorScheme scheme, Map<String, String> formats) {
        paint(graphics, snapshot, channelIds, axis, width, scheme, formats, Map.of());
    }

    /**
     * As above; {@code valueNames} gives a channel the names its values stand for (a machine's state row): such a row
     * is a band per value with its name, 1-bit too, and «—» while it is Z.
     */
    public static void paint(Graphics2D graphics, WaveformSnapshot snapshot, List<String> channelIds, TimeAxis axis,
                             int width, ColorScheme scheme, Map<String, String> formats,
                             Map<String, LongFunction<String>> valueNames) {
        paint(graphics, snapshot, channelIds, axis, width, scheme, formats, valueNames, Map.of());
    }

    /**
     * As above; {@code valueColors} gives a named row the colours the user gave its values (a machine's states, hito
     * 3): a band of a value with a colour is filled with the scheme's {@link ColorScheme#waveStateFill} shade of it,
     * read now, and its name written in {@link ColorScheme#waveStateFillText}.
     */
    public static void paint(Graphics2D graphics, WaveformSnapshot snapshot, List<String> channelIds, TimeAxis axis,
                             int width, ColorScheme scheme, Map<String, String> formats,
                             Map<String, LongFunction<String>> valueNames,
                             Map<String, LongFunction<Optional<StateColor>>> valueColors) {
        paint(graphics, snapshot, channelIds, axis, width, scheme, formats, valueNames, valueColors,
                WaveMarks.plain(snapshot));
    }

    /** As above; {@code marks} says where «now» and the edges of the saved history are, and what the handle is. */
    static void paint(Graphics2D graphics, WaveformSnapshot snapshot, List<String> channelIds, TimeAxis axis,
                      int width, ColorScheme scheme, Map<String, String> formats,
                      Map<String, LongFunction<String>> valueNames,
                      Map<String, LongFunction<Optional<StateColor>>> valueColors, WaveMarks marks) {
        // Pure strokes: lines and the bus outlines land on the same pixel rows (normalization shifts paths by a row).
        Object strokeControl = graphics.getRenderingHint(RenderingHints.KEY_STROKE_CONTROL);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        try {
            paintRows(graphics, snapshot, channelIds, axis, width, scheme, formats, valueNames, valueColors, marks);
        } finally {
            graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                    strokeControl == null ? RenderingHints.VALUE_STROKE_DEFAULT : strokeControl);
        }
    }

    private static void paintRows(Graphics2D graphics, WaveformSnapshot snapshot, List<String> channelIds,
                                  TimeAxis axis, int width, ColorScheme scheme, Map<String, String> formats,
                                  Map<String, LongFunction<String>> valueNames,
                                  Map<String, LongFunction<Optional<StateColor>>> valueColors,
                                  WaveMarks marks) {
        int height = channelIds.size() * rowHeight();
        graphics.setColor(scheme.diagramBackground());
        graphics.fill(new Rectangle2D.Double(0, 0, width, height));
        paintGrid(graphics, axis, height, scheme);
        long recordedUntil = Math.max(snapshot.time(), snapshot.headTime());
        for (int row = 0; row < channelIds.size(); row++) {
            Optional<Trace> trace = snapshot.trace(channelIds.get(row));
            if (trace.isPresent()) {
                paintRow(graphics, trace.get(), row * rowHeight(), axis, width, recordedUntil, scheme,
                        formats.getOrDefault(channelIds.get(row), Probe.FORMAT_HEX),
                        valueNames.get(channelIds.get(row)), valueColors.get(channelIds.get(row)));
            }
        }
        paintDimmedFuture(graphics, marks.now(), snapshot.headTime(), axis, width, height, scheme);
        paintNoHistory(graphics, snapshot, channelIds, marks, axis, width, height, scheme);
        paintNewest(graphics, marks, axis, width, height, scheme);
        paintNow(graphics, marks, axis, width, height, scheme);
        OptionalLong cursor = axis.cursor();
        if (cursor.isPresent()) {
            double x = pixel(axis.xOf(cursor.getAsLong()));
            graphics.setColor(scheme.selection());
            graphics.setStroke(LINE);
            graphics.draw(new Line2D.Double(x, 0, x, height));
        }
    }

    /**
     * After a rewind the recording reaches past «now» ({@code snapshot.headTime() > snapshot.time()}): what lies
     * after now is the future, veiled with the diagram's background (read from {@code scheme} now) so it stays
     * readable but clearly apart; the veil starts where now is, over the whole height.
     */
    private static void paintDimmedFuture(Graphics2D graphics, long now, long head, TimeAxis axis, int width,
                                          int height, ColorScheme scheme) {
        if (head <= now) {
            return;
        }
        double left = Math.max(0, Math.floor(axis.xOf(now)));
        if (left >= width) {
            return;
        }
        Color background = scheme.diagramBackground();
        graphics.setColor(new Color(background.getRed(), background.getGreen(), background.getBlue(),
                FUTURE_VEIL_ALPHA));
        graphics.fill(new Rectangle2D.Double(left, 0, width - left, height));
    }

    /**
     * The line of «now» (at {@code marks.now()}), in {@link ColorScheme#waveNow} and two pixels wide, so it is not
     * taken for the cursor (which is painted over it: both are at now after a step), grey while the handle cannot be
     * used. At the right edge, where «Seguir» keeps it, it stays inside. A soft band along it shows the pointer on
     * the handle or dragging it, and the handle's point enters the plot.
     */
    private static void paintNow(Graphics2D graphics, WaveMarks marks, TimeAxis axis, int width, int height,
                                 ColorScheme scheme) {
        double left = nowLeft(axis, marks.now(), width);
        if (left > width) {
            return;
        }
        Color color = marks.usable() ? scheme.waveNow() : scheme.waveNowOff();
        if (marks.lit() || marks.dragging()) {
            double band = scaled(BAND_WIDTH);
            graphics.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), BAND_ALPHA));
            graphics.fill(new Rectangle2D.Double(left + scaled(NOW_WIDTH) / 2.0 - band / 2, 0, band, height));
        }
        graphics.setColor(color);
        graphics.fill(new Rectangle2D.Double(left, 0, scaled(NOW_WIDTH), height));
        int rulerHeight = TimeRuler.rulerHeight();
        Graphics2D shifted = (Graphics2D) graphics.create();
        try {
            shifted.translate(0, -rulerHeight);
            NowHandle.paint(shifted, scheme, marks, nowMiddle(axis, marks.now(), width), width, rulerHeight);
        } finally {
            shifted.dispose();
        }
    }

    /** A thin line at the newest simulated instant, while now is behind it. */
    private static void paintNewest(Graphics2D graphics, WaveMarks marks, TimeAxis axis, int width, int height,
                                    ColorScheme scheme) {
        if (marks.newest().isEmpty() || marks.newest().getAsLong() <= marks.now()) {
            return;
        }
        double x = Math.floor(axis.xOf(marks.newest().getAsLong()));
        if (x >= 0 && x < width) {
            graphics.setColor(scheme.diagramTrace());
            graphics.fill(new Rectangle2D.Double(x, 0, Math.max(1, scaled(1)), height));
        }
    }

    /**
     * What was recorded before the oldest instant the history keeps (where there are waves) is veiled and hatched,
     * with a thin line at the edge and «sin historia» where it fits.
     */
    private static void paintNoHistory(Graphics2D graphics, WaveformSnapshot snapshot, List<String> channelIds,
                                       WaveMarks marks, TimeAxis axis, int width, int height, ColorScheme scheme) {
        if (marks.historyFrom().isEmpty()) {
            return;
        }
        long oldest = marks.historyFrom().getAsLong();
        OptionalLong firstWave = channelIds.stream().map(snapshot::trace).flatMap(Optional::stream)
                .map(Trace::firstTime).flatMapToLong(OptionalLong::stream).min();
        if (firstWave.isEmpty() || firstWave.getAsLong() >= oldest) {
            return;
        }
        double edge = Math.floor(axis.xOf(oldest));
        double from = Math.max(0, Math.floor(axis.xOf(firstWave.getAsLong())));
        double to = Math.min(edge, width);
        if (to <= from) {
            return;
        }
        Shape clip = graphics.getClip();
        graphics.clip(new Rectangle2D.Double(from, 0, to - from, height));
        Color background = scheme.diagramBackground();
        graphics.setColor(new Color(background.getRed(), background.getGreen(), background.getBlue(), VEIL_ALPHA));
        graphics.fill(new Rectangle2D.Double(from, 0, to - from, height));
        Color trace = scheme.diagramTrace();
        graphics.setColor(new Color(trace.getRed(), trace.getGreen(), trace.getBlue(), HISTORY_HATCH_ALPHA));
        graphics.setStroke(LINE);
        double spacing = scaled(HISTORY_HATCH_SPACING);
        for (double x = Math.floor((from - height) / spacing) * spacing; x < to; x += spacing) {
            graphics.draw(new Line2D.Double(x, height, x + height, 0));
        }
        graphics.setClip(clip);
        if (edge >= 0 && edge < width) {
            graphics.setColor(trace);
            graphics.fill(new Rectangle2D.Double(edge, 0, Math.max(1, scaled(1)), height));
            paintNoHistoryLabel(graphics, from, edge, height, scheme);
        }
    }

    /** «sin historia» at the foot of the hatched part, against the background, when it fits there. */
    private static void paintNoHistoryLabel(Graphics2D graphics, double from, double edge, int height,
                                            ColorScheme scheme) {
        Font font = UIManager.getFont("Label.font");
        if (font == null) {
            return;
        }
        graphics.setFont(font.deriveFont(busTextSize()));
        FontMetrics metrics = graphics.getFontMetrics();
        String label = Messages.text("waveform.noHistory");
        int padding = scaled(4);
        int room = metrics.stringWidth(label) + 2 * padding;
        if (edge - from < room + padding) {
            return;
        }
        double left = edge - room - padding;
        double top = height - metrics.getHeight() - padding;
        graphics.setColor(scheme.diagramBackground());
        graphics.fill(new Rectangle2D.Double(left, top, room, metrics.getHeight() + padding));
        graphics.setColor(scheme.diagramTrace());
        graphics.drawString(label, (float) (left + padding), (float) (top + metrics.getAscent()));
    }

    /** Where the line of «now» starts: inside the plot when now is its right edge; past {@code width} out of sight. */
    private static double nowLeft(TimeAxis axis, long now, int width) {
        double x = Math.floor(axis.xOf(now));
        return x <= width ? Math.min(x, width - scaled(NOW_WIDTH)) : x;
    }

    /** The middle of the line of «now», where the ruler's mark points. */
    static int nowMiddle(TimeAxis axis, long now, int width) {
        return (int) nowLeft(axis, now, width) + scaled(NOW_WIDTH) / 2;
    }

    /**
     * Draws one row of equal steps instead of a recording (a machine test's columns, hito 4): {@code values.get(k)}
     * from {@code left + k · stepWidth} to the next step, equal neighbours joined into one segment, with the same
     * levels, edges, bands, names and colours as a recorded row ({@link #paint}); an empty value is hatched as a gap.
     * The row is {@link #rowHeight()} tall from {@code top}.
     */
    public static void paintSteps(Graphics2D graphics, List<Optional<Value>> values, double left, double stepWidth,
                                  double top, ColorScheme scheme, LongFunction<String> names,
                                  LongFunction<Optional<StateColor>> colours) {
        Object strokeControl = graphics.getRenderingHint(RenderingHints.KEY_STROKE_CONTROL);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        try {
            int start = 0;
            for (int index = 1; index <= values.size(); index++) {
                if (index < values.size() && values.get(index).equals(values.get(start))) {
                    continue;
                }
                double right = left + index * stepWidth;
                paintSegment(graphics, values.get(start), left + start * stepWidth, right, top, scheme,
                        Probe.FORMAT_HEX, names, colours);
                if (index < values.size()) {
                    paintEdge(graphics, levelOf(values.get(start), names), levelOf(values.get(index), names), right,
                            top, scheme);
                }
                start = index;
            }
        } finally {
            graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                    strokeControl == null ? RenderingHints.VALUE_STROKE_DEFAULT : strokeControl);
        }
    }

    static double highY(double top) {
        return top + scaled(LEVEL_MARGIN) + 0.5;
    }

    static double lowY(double top) {
        return top + rowHeight() - scaled(LEVEL_MARGIN) - 0.5;
    }

    static double middleY(double top) {
        return top + rowHeight() / 2 + 0.5;
    }

    /** The center of the pixel column {@code x} falls in, so a one-pixel line covers exactly that column. */
    static double pixel(double x) {
        return Math.floor(x) + 0.5;
    }

    static Level levelOf(Optional<Value> value) {
        if (value.isEmpty()) {
            return Level.GAP;
        }
        Value present = value.get();
        if (present.conflict()) {
            return Level.CONFLICT;
        }
        if (present.isFullyHighImpedance()) {
            return Level.HIGH_IMPEDANCE;
        }
        if (present.width() > 1) {
            return Level.BUS;
        }
        return present.bits() != 0 ? Level.HIGH : Level.LOW;
    }

    /** As {@link #levelOf(Optional)}; in a named row every value but a gap or a conflict is a band. */
    static Level levelOf(Optional<Value> value, LongFunction<String> names) {
        Level level = levelOf(value);
        return names != null && level != Level.GAP && level != Level.CONFLICT ? Level.BUS : level;
    }

    private static void paintGrid(Graphics2D graphics, TimeAxis axis, int height, ColorScheme scheme) {
        graphics.setColor(scheme.diagramGrid());
        graphics.setStroke(LINE);
        if (axis.showsUnitGrid()) {
            for (long unit = (long) Math.ceil(axis.startTime()); unit <= axis.endTime(); unit++) {
                double x = pixel(axis.xOf(unit));
                graphics.draw(new Line2D.Double(x, 0, x, height));
            }
        }
        for (long tick : axis.ticks()) {
            double x = pixel(axis.xOf(tick));
            graphics.draw(new Line2D.Double(x, 0, x, height));
        }
    }

    /**
     * Draws one row and returns how many positions it visited (for tests: at most about two per pixel column). Walks
     * the events by index; when the next event falls in the same pixel column, the column becomes a full-height bar
     * and the walk jumps to the first event of the next column, so the cost scales with the width of the plot.
     */
    static int paintRow(Graphics2D graphics, Trace trace, double top, TimeAxis axis, int width, long now,
                        ColorScheme scheme) {
        return paintRow(graphics, trace, top, axis, width, now, scheme, Probe.FORMAT_HEX);
    }

    static int paintRow(Graphics2D graphics, Trace trace, double top, TimeAxis axis, int width, long now,
                        ColorScheme scheme, String format) {
        return paintRow(graphics, trace, top, axis, width, now, scheme, format, null);
    }

    /** As above; a non-null {@code names} draws every value as a named band ({@link #paint} with value names). */
    static int paintRow(Graphics2D graphics, Trace trace, double top, TimeAxis axis, int width, long now,
                        ColorScheme scheme, String format, LongFunction<String> names) {
        return paintRow(graphics, trace, top, axis, width, now, scheme, format, names, null);
    }

    /** As above; a non-null {@code colours} fills the band of each value that has a colour with it. */
    static int paintRow(Graphics2D graphics, Trace trace, double top, TimeAxis axis, int width, long now,
                        ColorScheme scheme, String format, LongFunction<String> names,
                        LongFunction<Optional<StateColor>> colours) {
        OptionalLong first = trace.firstTime();
        if (first.isEmpty()) {
            return 0;
        }
        if (trace.truncated()) {
            double right = Math.min(width, axis.xOf(first.getAsLong()));
            if (right > 0) {
                hatch(graphics, 0, right, top, scheme);
            }
        }
        long from = Math.max(first.getAsLong(), (long) Math.floor(axis.startTime()));
        long to = Math.min(now, (long) Math.ceil(axis.endTime()));
        if (to < from) {
            return 0;
        }
        int eventCount = trace.eventCount();
        Optional<Value> value = trace.valueAt(from);
        long segmentStart = from;
        int visited = 0;
        int index = trace.firstIndexAtOrAfter(from + 1);
        while (index < eventCount && trace.eventTime(index) <= to) {
            visited++;
            long time = trace.eventTime(index);
            double right = axis.xOf(time);
            double column = Math.floor(right);
            long nextColumnTime = Math.max(time + 1, (long) Math.ceil(axis.timeAt(column + 1)));
            int next = index + 1;
            paintSegment(graphics, value, axis.xOf(segmentStart), right, top, scheme, format, names, colours);
            if (next < eventCount && trace.eventTime(next) < nextColumnTime && trace.eventTime(next) <= to) {
                graphics.setColor(scheme.diagramTrace());
                graphics.setStroke(LINE);
                graphics.draw(new Line2D.Double(pixel(right), highY(top), pixel(right), lowY(top)));
                int last = trace.firstIndexAtOrAfter(Math.min(nextColumnTime, to + 1)) - 1;
                value = trace.eventValue(last);
                segmentStart = trace.eventTime(last);
                index = last + 1;
            } else {
                Optional<Value> after = trace.eventValue(index);
                paintEdge(graphics, levelOf(value, names), levelOf(after, names), right, top, scheme);
                value = after;
                segmentStart = time;
                index = next;
            }
        }
        paintSegment(graphics, value, axis.xOf(segmentStart), axis.xOf(to), top, scheme, format, names,
                colours);
        return visited;
    }

    private static void paintSegment(Graphics2D graphics, Optional<Value> value, double left, double right,
                                     double top, ColorScheme scheme, String format,
                                     LongFunction<String> names, LongFunction<Optional<StateColor>> colours) {
        if (right <= left) {
            return;
        }
        graphics.setStroke(LINE);
        switch (levelOf(value, names)) {
            case HIGH, LOW -> {
                double y = levelOf(value) == Level.HIGH ? highY(top) : lowY(top);
                graphics.setColor(scheme.diagramTrace());
                graphics.draw(new Line2D.Double(left, y, right, y));
            }
            case HIGH_IMPEDANCE -> {
                graphics.setColor(scheme.diagramTrace());
                graphics.setStroke(HIGH_IMPEDANCE);
                graphics.draw(new Line2D.Double(left, middleY(top), right, middleY(top)));
            }
            case CONFLICT -> {
                graphics.setColor(scheme.wireConflict());
                graphics.fill(new Rectangle2D.Double(left, highY(top), right - left, lowY(top) - highY(top)));
                if (value.orElseThrow().width() > 1 || names != null) {
                    paintText(graphics, BusValueText.CONFLICT, left, right, top, scheme.diagramTrace());
                }
            }
            case BUS -> {
                Optional<StateColor> colour = colourOf(value, names, colours);
                Shape band = hexagon(left, right, top);
                colour.ifPresent(found -> {
                    graphics.setColor(scheme.waveStateFill(found));
                    graphics.fill(band);
                });
                graphics.setColor(scheme.diagramTrace());
                graphics.draw(band);
                Color textColor = colour.map(scheme::waveStateFillText).orElseGet(scheme::diagramTrace);
                if (names != null) {
                    paintName(graphics, ChannelRows.valueText(value, format, names), left, right, top, textColor);
                } else {
                    paintText(graphics, busText(value.orElseThrow(), format), left, right, top, textColor);
                }
            }
            case GAP -> hatch(graphics, left, right, top, scheme);
        }
    }

    /** The colour of a named band's value, when the row has colours and the value is a whole code. */
    private static Optional<StateColor> colourOf(Optional<Value> value, LongFunction<String> names,
                                                 LongFunction<Optional<StateColor>> colours) {
        if (names == null || colours == null || value.isEmpty() || !value.get().isFullyDefined()) {
            return Optional.empty();
        }
        return colours.apply(value.get().bits());
    }

    /** The text of a bus segment in a channel's {@code format}: {@code 0x66} or {@code 'f'}. */
    static String busText(Value value, String format) {
        return BusValueText.of(value, format);
    }

    /** A vertical line where one bit changes between levels (Z counts as the middle); buses pinch in their outline. */
    private static void paintEdge(Graphics2D graphics, Level before, Level after, double x, double top,
                                  ColorScheme scheme) {
        if (before == after || !isLine(before) || !isLine(after)) {
            return;
        }
        graphics.setColor(scheme.diagramTrace());
        graphics.setStroke(LINE);
        graphics.draw(new Line2D.Double(pixel(x), heightOf(before, top), pixel(x), heightOf(after, top)));
    }

    private static boolean isLine(Level level) {
        return level == Level.HIGH || level == Level.LOW || level == Level.HIGH_IMPEDANCE;
    }

    private static double heightOf(Level level, double top) {
        return switch (level) {
            case HIGH -> highY(top);
            case LOW -> lowY(top);
            default -> middleY(top);
        };
    }

    private static Shape hexagon(double left, double right, double top) {
        double slant = Math.min(BUS_SLANT, (right - left) / 2);
        Path2D.Double shape = new Path2D.Double();
        shape.moveTo(left, middleY(top));
        shape.lineTo(left + slant, highY(top));
        shape.lineTo(right - slant, highY(top));
        shape.lineTo(right, middleY(top));
        shape.lineTo(right - slant, lowY(top));
        shape.lineTo(left + slant, lowY(top));
        shape.closePath();
        return shape;
    }

    /**
     * A value's name centered in its band, {@linkplain #fittedName shortened} when the band is too narrow for it: a
     * name cut short still tells the states apart, a number cut short would lie, so only names are shortened.
     */
    private static void paintName(Graphics2D graphics, String name, double left, double right, double top,
                                  Color color) {
        FontMetrics metrics = graphics.getFontMetrics(graphics.getFont().deriveFont(busTextSize()));
        String fitted = fittedName(name, metrics, right - left - 2 * TEXT_MARGIN);
        if (!fitted.isEmpty()) {
            paintText(graphics, fitted, left, right, top, color);
        }
    }

    /** {@code text} centered in the band, only when it fits between the slants. */
    private static void paintText(Graphics2D graphics, String text, double left, double right, double top,
                                  Color color) {
        Font font = graphics.getFont().deriveFont(busTextSize());
        FontMetrics metrics = graphics.getFontMetrics(font);
        int textWidth = metrics.stringWidth(text);
        if (textWidth + 2 * TEXT_MARGIN > right - left) {
            return;
        }
        graphics.setFont(font);
        graphics.setColor(color);
        float x = (float) ((left + right - textWidth) / 2);
        float baseline = (float) (middleY(top) + (metrics.getAscent() - metrics.getDescent()) / 2.0);
        graphics.drawString(text, x, baseline);
    }

    /**
     * What of a value's name fits in {@code room} pixels: the whole name; else its start with «…» («AMA…»); else its
     * first letter; else nothing. The hover tooltip of the plot says the whole name ({@link WaveformPanel}).
     */
    static String fittedName(String text, FontMetrics metrics, double room) {
        if (metrics.stringWidth(text) <= room) {
            return text;
        }
        for (int end = text.offsetByCodePoints(text.length(), -1); end > 0;
             end = text.offsetByCodePoints(end, -1)) {
            String shortened = text.substring(0, end) + ELLIPSIS;
            if (metrics.stringWidth(shortened) <= room) {
                return shortened;
            }
        }
        if (text.isEmpty()) {
            return text;
        }
        String firstLetter = text.substring(0, text.offsetByCodePoints(0, 1));
        return metrics.stringWidth(firstLetter) <= room ? firstLetter : "";
    }

    private static void hatch(Graphics2D graphics, double left, double right, double top, ColorScheme scheme) {
        Shape previousClip = graphics.getClip();
        double bandTop = highY(top);
        double bandBottom = lowY(top);
        double height = bandBottom - bandTop;
        graphics.clip(new Rectangle2D.Double(left, bandTop - 0.5, right - left, height + 1));
        graphics.setColor(scheme.diagramGrid());
        graphics.setStroke(LINE);
        double start = Math.floor((left - height) / HATCH_SPACING) * HATCH_SPACING;
        for (double x = start; x < right; x += HATCH_SPACING) {
            graphics.draw(new Line2D.Double(x, bandBottom, x + height, bandTop));
        }
        graphics.setClip(previousClip);
    }
}
