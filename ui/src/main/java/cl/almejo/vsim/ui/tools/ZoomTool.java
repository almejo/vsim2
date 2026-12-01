package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.ui.canvas.ZoomCursors;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * «Zoom» (zoom spec §4): drag a rectangle and the pane travels until it fills the pane exactly; a click zooms one step
 * in around the point, Alt+click, Shift+click or a right click one step out. While dragging, the rectangle shows the
 * zoom the release would give. Esc drops a rectangle being dragged; with none, it goes back to the default tool.
 * A view tool like Mover vista: no document change, no autoscroll, and the gesture stays in the pane pressed. The
 * press itself is a {@link ZoomPress}, which a machine's diagram uses too.
 */
public final class ZoomTool implements Tool {

    private static final int BAND_FILL_ALPHA = 40;
    private static final float BAND_WIDTH = 1f;

    /** The press under way; empty with none (or after Esc dropped it). */
    private Optional<ZoomPress> press = Optional.empty();
    private CanvasCursor shownCursor = CanvasCursor.ZOOM_IN;

    @Override
    public void deactivated(ToolContext context) {
        press = Optional.empty();
    }

    @Override
    public void mousePressed(ToolContext context, CanvasMouseEvent event) {
        if (event.button() == CanvasMouseEvent.MIDDLE) {
            return;
        }
        press = Optional.of(ZoomPress.start(event.screenPosition(), event.button(), event.shiftDown(),
                event.altDown(), context.viewSize()));
    }

    @Override
    public void mouseDragged(ToolContext context, CanvasMouseEvent event) {
        if (press.isEmpty()) {
            return;
        }
        if (press.get().drag(event.screenPosition(), context.viewSize()) && press.get().primary()) {
            show(context, CanvasCursor.CROSSHAIR);
        }
        if (band() != null) {
            context.repaint();
        }
    }

    @Override
    public void mouseReleased(ToolContext context, CanvasMouseEvent event) {
        if (press.isEmpty()) {
            return;
        }
        Optional<ZoomPress.Release> release = press.get().release(context.viewport(), context.viewSize());
        press = Optional.empty();
        release.ifPresent(found -> apply(context, found));
        show(context, magnifier(event.shiftDown(), event.altDown()));
        context.repaint();
    }

    private static void apply(ToolContext context, ZoomPress.Release release) {
        switch (release) {
            case ZoomPress.Release.Region region -> context.zoomTo(region.target());
            case ZoomPress.Release.Step step -> context.zoomAt(step.at(), step.zoom());
        }
    }

    @Override
    public void mouseMoved(ToolContext context, CanvasMouseEvent event) {
        show(context, magnifier(event.shiftDown(), event.altDown()));
    }

    /** Escape drops the rectangle being dragged (the tool stays); with none, it goes back to the default tool. */
    @Override
    public boolean keyPressed(ToolContext context, int keyCode, boolean shiftDown) {
        if (keyCode != KeyEvent.VK_ESCAPE) {
            return false;
        }
        if (press.isPresent()) {
            boolean hadBand = band() != null;
            press = Optional.empty();
            show(context, magnifier(shiftDown, false));
            if (hadBand) {
                context.repaint();
            }
            return true;
        }
        context.useDefaultTool();
        return true;
    }

    /** Alt or Shift turn the magnifier's «+» into a «−» (Ctrl means nothing here); a rectangle keeps the crosshair. */
    @Override
    public boolean modifiersChanged(ToolContext context, boolean shiftDown, boolean controlDown, boolean altDown) {
        if (band() == null) {
            show(context, magnifier(shiftDown, altDown));
        }
        return false;
    }

    @Override
    public boolean animatesOutline() {
        return band() != null;
    }

    /**
     * The rectangle and the zoom it would give, in screen pixels: the graphics come in document units, so the
     * viewport's transform is undone and the band keeps one logical pixel at any zoom.
     */
    @Override
    public void paintOverlay(Graphics2D graphics, ToolContext context) {
        Rectangle2D band = band();
        if (band == null) {
            return;
        }
        Graphics2D screen = (Graphics2D) graphics.create();
        try {
            AffineTransform document = context.viewport().documentTransform();
            screen.transform(document.createInverse());
            RubberBand.paint(screen, band, context.scheme().selection(), BAND_FILL_ALPHA, BAND_WIDTH,
                    context.selectionDashPhase());
            press.orElseThrow().paintTargetLabel(screen, context.viewport(), context.viewSize(),
                    context.scheme().text(), context.scheme().background());
        } catch (NoninvertibleTransformException exception) {
            // a viewport always has a positive zoom; nothing to paint otherwise
        } finally {
            screen.dispose();
        }
    }

    @Override
    public Cursor cursor() {
        return ZoomCursors.zoomIn();
    }

    /** The rectangle being dragged in screen pixels of the pane (clamped to it), or null when none is. */
    Rectangle2D band() {
        return press.flatMap(ZoomPress::band).orElse(null);
    }

    /** «250 %»: the zoom the release would give, while a rectangle is dragged. */
    Optional<String> targetLabel(ToolContext context) {
        return press.flatMap(found -> found.targetLabel(context.viewport(), context.viewSize()));
    }

    private static CanvasCursor magnifier(boolean shiftDown, boolean altDown) {
        return shiftDown || altDown ? CanvasCursor.ZOOM_OUT : CanvasCursor.ZOOM_IN;
    }

    private void show(ToolContext context, CanvasCursor cursor) {
        if (cursor != shownCursor) {
            shownCursor = cursor;
            context.setCursor(cursor);
        }
    }
}
