package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.ui.canvas.Viewport;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The zoom gesture both canvases share (the circuit's {@link ZoomTool} and a machine's diagram): a click steps the
 * zoom in or out around the point, a primary drag past the threshold frames the region to show.
 */
class ZoomPressTest {

    private static final Dimension PANE = new Dimension(800, 600);
    private final Viewport viewport = new Viewport();

    private static ZoomPress press(int button, boolean shiftDown, boolean altDown) {
        return ZoomPress.start(new Point2D.Double(100, 100), button, shiftDown, altDown, PANE);
    }

    @Test
    void aClickZoomsOneStepInAroundThePoint() {
        ZoomPress press = press(CanvasMouseEvent.PRIMARY, false, false);

        assertThat(press.band()).isEmpty();
        assertThat(press.release(viewport, PANE)).contains(
                new ZoomPress.Release.Step(new Point2D.Double(100, 100), viewport.zoom() * Viewport.ZOOM_STEP));
    }

    @Test
    void shiftAltOrTheSecondaryButtonZoomOut() {
        double out = viewport.zoom() / Viewport.ZOOM_STEP;

        assertThat(press(CanvasMouseEvent.PRIMARY, true, false).release(viewport, PANE))
                .hasValueSatisfying(release -> assertThat(((ZoomPress.Release.Step) release).zoom()).isEqualTo(out));
        assertThat(press(CanvasMouseEvent.PRIMARY, false, true).release(viewport, PANE))
                .hasValueSatisfying(release -> assertThat(((ZoomPress.Release.Step) release).zoom()).isEqualTo(out));
        assertThat(press(CanvasMouseEvent.SECONDARY, false, false).release(viewport, PANE))
                .hasValueSatisfying(release -> assertThat(((ZoomPress.Release.Step) release).zoom()).isEqualTo(out));
    }

    @Test
    void aPrimaryDragPastTheThresholdFramesARegionClampedToThePane() {
        ZoomPress press = press(CanvasMouseEvent.PRIMARY, false, false);

        assertThat(press.drag(new Point2D.Double(103, 103), PANE)).as("not yet past 5 px").isFalse();
        assertThat(press.band()).isEmpty();
        assertThat(press.drag(new Point2D.Double(900, 400), PANE)).as("now a rectangle").isTrue();

        assertThat(press.band()).contains(new Rectangle2D.Double(100, 100, 700, 300));
        assertThat(press.release(viewport, PANE)).hasValueSatisfying(release ->
                assertThat(release).isInstanceOf(ZoomPress.Release.Region.class));
    }

    @Test
    void aSecondaryDragDoesNothing() {
        ZoomPress press = press(CanvasMouseEvent.SECONDARY, false, false);
        press.drag(new Point2D.Double(300, 300), PANE);

        assertThat(press.band()).isEmpty();
        assertThat(press.release(viewport, PANE)).isEqualTo(Optional.empty());
    }
}
