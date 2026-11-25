package cl.almejo.vsim.ui.minimap;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.util.List;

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
        Font deviceTitleFont = titleFont.deriveFont((float) (titleFont.getSize2D() * deviceScale));
        List<MapItem> frames = items.stream().filter(item -> item.kind() == MapItem.Kind.FRAME).toList();
        frames.forEach(this::drawFrameBox);
        if (MapPicture.drawsWires(layout.scale())) {
            graphics.setColor(colours.wire());
            content.lines().forEach(this::drawLine);
        }
        double leastSide = partCount(items) < SPARSE_PARTS ? SPARSE_LEAST_SIDE : CROWDED_LEAST_SIDE;
        // notes before parts: the picture is opaque, so a note drawn last would hide the parts under it
        graphics.setColor(colours.note());
        items.stream().filter(item -> item.kind() == MapItem.Kind.NOTE)
                .forEach(note -> fill(deviceBox(layout.toMap(note.bounds()), leastSide)));
        Color faintPart = MapColours.fainter(colours.part(), FAINT_ALPHA, colours.background());
        for (MapItem item : items) {
            if (item.kind() == MapItem.Kind.PART) {
                Rectangle2D box = layout.toMap(item.bounds());
                boolean faint = leastSide < SPARSE_LEAST_SIDE
                        && Math.max(box.getWidth(), box.getHeight()) < FAINT_BELOW;
                graphics.setColor(faint ? faintPart : colours.part());
                fill(deviceBox(box, leastSide));
            }
        }
        frames.forEach(frame -> drawFrameTitle(frame, titleFont, deviceTitleFont));
    }

    private void fill(Rectangle box) {
        graphics.fillRect(box.x, box.y, box.width, box.height);
    }

    private static long partCount(List<MapItem> items) {
        return items.stream().filter(item -> item.kind() == MapItem.Kind.PART).count();
    }

    private void drawFrameBox(MapItem frame) {
        Rectangle box = deviceBox(layout.toMap(frame.bounds()), 0);
        graphics.setColor(colours.frameFill());
        fill(box);
        graphics.setColor(colours.frameOutline());
        graphics.drawRect(box.x, box.y, Math.max(0, box.width - 1), Math.max(0, box.height - 1));
    }

    private void drawFrameTitle(MapItem frame, Font titleFont, Font deviceTitleFont) {
        Rectangle2D logicalBox = layout.toMap(frame.bounds());
        // the title is fitted in logical pixels with the logical font, then written with the device one
        FontMetrics logicalMetrics = graphics.getFontMetrics(titleFont);
        if (logicalBox.getHeight() >= logicalMetrics.getHeight() + 2.0 * MapPicture.TITLE_INSET) {
            MapPicture.fittedTitle(frame.name(), logicalBox.getWidth(), logicalMetrics)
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
            int inset = (int) Math.round(MapPicture.TITLE_INSET * deviceScale);
            titleGraphics.setColor(colours.frameFill());
            titleGraphics.fillRect(box.x, box.y, metrics.stringWidth(title) + 2 * inset,
                    metrics.getHeight() + 2 * inset);
            titleGraphics.setColor(colours.frameTitle());
            titleGraphics.drawString(title, box.x + inset, box.y + inset + metrics.getAscent());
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
