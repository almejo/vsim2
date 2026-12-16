package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.tools.RubberBand;
import cl.almejo.vsim.ui.tools.ZoomPress;

import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * The toolbar's zoom tool on a machine's diagram: the same {@link ZoomPress} as on the circuit's canvas (a click zooms
 * in around the point, Shift, Alt or the right button zoom out, a drag with the left button frames a rectangle that
 * fills the diagram's area on release, its zoom written beside it), fed by the diagram's mouse.
 */
final class MachineZoomGesture {

    private static final int BAND_FILL_ALPHA = 40;
    private static final float BAND_WIDTH = 1f;

    private final MachineCanvas canvas;
    /** The press under way; empty with none. */
    private Optional<ZoomPress> press = Optional.empty();

    MachineZoomGesture(MachineCanvas canvas) {
        this.canvas = canvas;
    }

    void pressed(MouseEvent event) {
        if (SwingUtilities.isMiddleMouseButton(event)) {
            return;
        }
        press = Optional.of(ZoomPress.start(event.getPoint(), event.getButton(),
                ZoomPress.zoomsOut(event.getButton(), event.isShiftDown(), event.isAltDown()), canvas.getSize()));
    }

    void dragged(MouseEvent event) {
        if (press.isEmpty()) {
            return;
        }
        press.get().drag(event.getPoint(), canvas.getSize());
        if (band().isPresent()) {
            canvas.repaint();
        }
    }

    void released(MouseEvent event) {
        if (press.isEmpty()) {
            return;
        }
        Dimension size = canvas.getSize();
        Viewport viewport = canvas.viewport();
        Optional<ZoomPress.Release> release = press.get().release(viewport, size);
        press = Optional.empty();
        release.ifPresent(found -> apply(viewport, size, found));
        canvas.repaint();
    }

    private static void apply(Viewport viewport, Dimension size, ZoomPress.Release release) {
        switch (release) {
            case ZoomPress.Release.Region region -> viewport.showAt(region.target().zoom(),
                    region.target().centerX(), region.target().centerY(), size.width, size.height);
            case ZoomPress.Release.Step step -> viewport.zoomAt(step.at().getX(), step.at().getY(), step.zoom());
        }
    }

    /** Drops the press under way (Esc, or the tool put down); the rectangle goes with it. */
    void drop() {
        boolean hadBand = band().isPresent();
        press = Optional.empty();
        if (hadBand) {
            canvas.repaint();
        }
    }

    /** The rectangle being dragged, in screen pixels of the canvas; empty when none is. */
    Optional<Rectangle2D> band() {
        return press.flatMap(ZoomPress::band);
    }

    /** Paints the rectangle and the zoom it would give over the canvas, in screen pixels (colours read now). */
    void paint(Graphics2D screen, ColorScheme scheme, double antsPhase) {
        Optional<Rectangle2D> band = band();
        if (band.isEmpty()) {
            return;
        }
        RubberBand.paint(screen, band.get(), MachineColors.selection(scheme), BAND_FILL_ALPHA, BAND_WIDTH, antsPhase);
        press.orElseThrow().paintTargetLabel(screen, canvas.viewport(), canvas.getSize(), scheme.text(),
                scheme.background());
    }
}
