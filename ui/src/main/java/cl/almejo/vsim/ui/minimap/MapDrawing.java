package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.paint.FallbackText;
import cl.almejo.vsim.ui.paint.PainterSupport;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Optional;

/**
 * Draws a {@link MapContent} simplified for the map, with the level of detail of spec §2: frames behind, wires as thin
 * lines (left out when they would merge), notes as faint boxes, parts as boxes that stay visible however small, and
 * the frames' titles last, each on a small patch of the frame's fill, so a frame crowded with parts keeps its name
 * readable. Back to front, once per cached image; the view box and the problem dots go on top every frame.
 *
 * <p>Draws straight in device pixels with whole-pixel rectangles and lines: Java2D's integer loops are several times
 * faster than shapes through a scaling transform, which keeps a CPU-sized map at 200 % under a frame's budget.
 */
final class MapDrawing {

    /* Under this many parts a circuit is sparse: every part keeps a box one can see (spec §2). */
    static final int SPARSE_PARTS = 200;
    /* The smallest part box in a sparse circuit, and in a crowded one (a 1–2 px dot), in logical pixels. */
    private static final double SPARSE_LEAST_SIDE = 3;
    private static final double CROWDED_LEAST_SIDE = 1.5;
    /* A crowded circuit's parts under this many pixels are faint dots, so thousands of them do not read as a blot. */
    private static final double FAINT_BELOW = 2;
    private static final int FAINT_ALPHA = 153;
    /** The space between a frame's border and its title. */
    static final int TITLE_INSET = 3;
    /* A frame narrower than this on the map has no title: a word cut to one letter only adds noise (spec §2). */
    private static final double TITLE_LEAST_FRAME_WIDTH = 40;
    private static final String ELLIPSIS = "…";
    /* Wires are drawn while the map shows at least this share of the circuit at 100 % (a neighbour wire 1 px away). */
    private static final double LEAST_WIRE_SCALE = 0.08;

    private final Graphics2D graphics;
    private final MapPicture.Layout layout;
    private final double deviceScale;
    private final MapColours colours;

    /** {@code graphics} draws on the image in device pixels (no transform); {@code layout} is in logical pixels. */
    MapDrawing(Graphics2D graphics, MapPicture.Layout layout, double deviceScale, MapColours colours) {
        this.graphics = graphics;
        this.layout = layout;
        this.deviceScale = deviceScale;
        this.colours = colours;
    }

    /** Draws {@code content} with frame titles in {@code titleFont} (logical size). */
    void draw(MapContent content, Font titleFont) {
        List<MapItem> items = content.items();
        List<MapItem> frames = ofKind(items, MapItem.Kind.FRAME);
        List<MapItem> parts = ofKind(items, MapItem.Kind.PART);
        boolean crowded = parts.size() >= SPARSE_PARTS;
        frames.forEach(this::drawFrameBox);
        if (drawsWires(layout.scale())) {
            graphics.setColor(colours.wire());
            content.lines().forEach(this::drawLine);
        }
        drawNotes(ofKind(items, MapItem.Kind.NOTE), crowded);
        drawParts(parts, crowded);
        drawTitles(frames, titleFont);
    }

    /**
     * Whether a map at {@code scale} map pixels per grid unit draws wires: only from 0.08 of the circuit's size at
     * 100 % up; below that neighbouring wires merge into a grey blot and only cost time.
     */
    static boolean drawsWires(double scale) {
        return scale / GridPoint.PIXELS_PER_UNIT >= LEAST_WIRE_SCALE;
    }

    /**
     * A frame's {@code title} as it fits in a frame {@code frameWidth} map pixels wide: whole, cut with «…», or
     * nothing when the frame is under 40 px wide or not even one letter and «…» fit.
     */
    static Optional<String> fittedTitle(String title, double frameWidth, FontMetrics metrics) {
        String trimmed = title.strip();
        if (frameWidth < TITLE_LEAST_FRAME_WIDTH || trimmed.isEmpty()) {
            return Optional.empty();
        }
        String fitted = PainterSupport.ellipsized(trimmed, metrics, frameWidth - 2.0 * TITLE_INSET);
        if (fitted.equals(ELLIPSIS)) {
            return Optional.empty();
        }
        return Optional.of(fitted.equals(trimmed) ? fitted : cutWithoutSpaceBeforeEllipsis(fitted));
    }

    /** «Banco de …» reads better as «Banco de…»: the space the cut left before the ellipsis goes. */
    private static String cutWithoutSpaceBeforeEllipsis(String cut) {
        return cut.substring(0, cut.length() - ELLIPSIS.length()).stripTrailing() + ELLIPSIS;
    }

    private static List<MapItem> ofKind(List<MapItem> items, MapItem.Kind kind) {
        return items.stream().filter(item -> item.kind() == kind).toList();
    }

    private static double leastSide(boolean crowded) {
        return crowded ? CROWDED_LEAST_SIDE : SPARSE_LEAST_SIDE;
    }

    /** Notes are drawn before the parts: the picture is opaque, so a note drawn last would hide the parts under it. */
    private void drawNotes(List<MapItem> notes, boolean crowded) {
        graphics.setColor(colours.note());
        notes.forEach(note -> fill(deviceBox(layout.toMap(note.bounds()), leastSide(crowded))));
    }

    private void drawParts(List<MapItem> parts, boolean crowded) {
        Color faintPart = MapColours.fainter(colours.part(), FAINT_ALPHA, colours.background());
        for (MapItem part : parts) {
            Rectangle2D box = layout.toMap(part.bounds());
            boolean faint = crowded && Math.max(box.getWidth(), box.getHeight()) < FAINT_BELOW;
            graphics.setColor(faint ? faintPart : colours.part());
            fill(deviceBox(box, leastSide(crowded)));
        }
    }

    private void drawTitles(List<MapItem> frames, Font titleFont) {
        Font deviceTitleFont = titleFont.deriveFont((float) (titleFont.getSize2D() * deviceScale));
        FontMetrics logicalMetrics = graphics.getFontMetrics(titleFont);
        frames.forEach(frame -> drawFrameTitle(frame, logicalMetrics, deviceTitleFont));
    }

    private void fill(Rectangle box) {
        graphics.fillRect(box.x, box.y, box.width, box.height);
    }

    private void drawFrameBox(MapItem frame) {
        Rectangle box = deviceBox(layout.toMap(frame.bounds()), 0);
        graphics.setColor(colours.frameFill());
        fill(box);
        graphics.setColor(colours.frameOutline());
        graphics.drawRect(box.x, box.y, Math.max(0, box.width - 1), Math.max(0, box.height - 1));
    }

    /** The title is fitted in logical pixels with the logical font's metrics, then written with the device font. */
    private void drawFrameTitle(MapItem frame, FontMetrics logicalMetrics, Font deviceTitleFont) {
        Rectangle2D logicalBox = layout.toMap(frame.bounds());
        if (logicalBox.getHeight() >= logicalMetrics.getHeight() + 2.0 * TITLE_INSET) {
            fittedTitle(frame.name(), logicalBox.getWidth(), logicalMetrics)
                    .ifPresent(title -> drawTitle(title, deviceBox(logicalBox, 0), deviceTitleFont));
        }
    }

    /** {@code title} at the top-left of the frame {@code box}, on a patch of the frame's fill that hides the parts. */
    private void drawTitle(String title, Rectangle box, Font deviceTitleFont) {
        Graphics2D titleGraphics = (Graphics2D) graphics.create();
        try {
            titleGraphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            // inside the outline, so the patch never covers the frame's edge
            titleGraphics.clip(new Rectangle(box.x + 1, box.y + 1, box.width - 2, box.height - 2));
            titleGraphics.setFont(deviceTitleFont);
            FontMetrics metrics = titleGraphics.getFontMetrics();
            int inset = (int) Math.round(TITLE_INSET * deviceScale);
            titleGraphics.setColor(colours.frameFill());
            titleGraphics.fillRect(box.x, box.y, FallbackText.stringWidth(metrics, title) + 2 * inset,
                    metrics.getHeight() + 2 * inset);
            titleGraphics.setColor(colours.frameTitle());
            FallbackText.draw(titleGraphics, title, box.x + inset, box.y + inset + metrics.getAscent());
        } finally {
            titleGraphics.dispose();
        }
    }

    private void drawLine(MapLine line) {
        graphics.drawLine(device(layout.toMapX(line.start().x())), device(layout.toMapY(line.start().y())),
                device(layout.toMapX(line.end().x())), device(layout.toMapY(line.end().y())));
    }

    /**
     * The logical {@code box} in whole device pixels, grown about its centre to at least {@code leastSide} logical
     * pixels on each side and never under one device pixel.
     */
    private Rectangle deviceBox(Rectangle2D box, double leastSide) {
        double width = Math.max(leastSide, box.getWidth()) * deviceScale;
        double height = Math.max(leastSide, box.getHeight()) * deviceScale;
        int left = (int) Math.round(box.getCenterX() * deviceScale - width / 2);
        int top = (int) Math.round(box.getCenterY() * deviceScale - height / 2);
        return new Rectangle(left, top, Math.max(1, (int) Math.round(width)), Math.max(1, (int) Math.round(height)));
    }

    private int device(double logical) {
        return (int) Math.round(logical * deviceScale);
    }
}
