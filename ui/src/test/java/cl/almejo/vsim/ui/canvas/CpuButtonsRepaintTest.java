package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.CpuButtonsFace.Control;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.paint.TestCpuPart;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** A CPU part is drawn with what the frame says of the simulation, and painted again when only that changes. */
class CpuButtonsRepaintTest {

    private OpenDocument openDocument;
    private LiveScreen screen;

    @AfterEach
    void close() {
        openDocument.close();
    }

    private void open(String type) {
        openDocument = OpenDocument.createEmpty(TestCpuPart.types());
        place(openDocument, type, 2, 2, Map.of());
        openDocument.pause();
        awaitSimulation(openDocument);
        screen = new LiveScreen(openDocument, 1);
        TestCpuPart.register(screen.painted.painters());
        screen.painted.canvas.refreshSnapshot();
        screen.painted.paintWhole();
        screen.catchUp();
        screen.wholes = 0;
    }

    private void changes(Runnable change) {
        change.run();
        awaitSimulation(openDocument);
        screen.painted.canvas.refreshSnapshot();
    }

    @Test
    void thePartIsPaintedAgainWhenOnlyRunningChanges() {
        open(TestCpuPart.TYPE);

        changes(openDocument::resume);

        assertThat(screen.wholes).isPositive();
    }

    @Test
    void thePartIsPaintedAgainWhenOnlyTheHistoryChanges() {
        open(TestCpuPart.TYPE);

        changes(() -> openDocument.setHistory(true, HistoryLimits.of(16 * HistoryLimits.BYTES_PER_MEGABYTE)));

        assertThat(screen.wholes).isPositive();
    }

    @Test
    void aCircuitWithNoCpuPartAsksForNothing() {
        open(StandardComponentTypes.AND);

        changes(openDocument::resume);
        changes(openDocument::pause);

        assertThat(screen.wholes).isZero();
    }

    @Test
    void thePausedButtonIsLitOnTheCanvasAndNoneOnAFrameWithoutTheState() {
        openDocument = OpenDocument.createEmpty(TestCpuPart.types());
        Component part = place(openDocument, TestCpuPart.TYPE, 0, 0, Map.of());
        openDocument.pause();
        awaitSimulation(openDocument);
        PainterRegistry painters = TestCpuPart.register(PainterRegistry.standard());
        CircuitRenderer renderer = new CircuitRenderer(openDocument.registry(), painters,
                new Appearance(ColorScheme.LIGHT));
        RenderState exported = new RenderState(openDocument.document(), openDocument.netlist(),
                openDocument.netlistToken(), openDocument.latestSnapshot(), Set.of(), 0, RenderState.NO_PROBLEM_GLOW);
        RenderState live = exported.withCpuButtons(Optional.of(CpuButtons.of(openDocument,
                openDocument.latestSnapshot())));

        assertThat(part.position().x()).isZero();
        assertThat(fill(renderer, live, Control.PAUSE)).isEqualTo(ColorScheme.LIGHT.selection());
        assertThat(fill(renderer, live, Control.PLAY)).isNotEqualTo(ColorScheme.LIGHT.selection());
        assertThat(fill(renderer, exported, Control.PAUSE)).isNotEqualTo(ColorScheme.LIGHT.selection());
    }

    private static Color fill(CircuitRenderer renderer, RenderState state, Control control) {
        BufferedImage image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        renderer.paint(graphics, state);
        graphics.dispose();
        java.awt.geom.Rectangle2D box = TestCpuPart.box(control);
        return new Color(image.getRGB((int) box.getX() + 3, (int) box.getCenterY()));
    }
}
