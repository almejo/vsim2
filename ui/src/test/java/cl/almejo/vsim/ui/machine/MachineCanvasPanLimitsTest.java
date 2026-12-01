package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The machine tab's panning never loses the diagram (hand test of hitos 5–7: «si queda vacío no sabemos dónde está el
 * grafo»), yet leaves room beside it to draw new states: a quarter of the view of it, or all of a small one, stays.
 */
class MachineCanvasPanLimitsTest {

    private static final int WIDTH = 800;
    private static final int HEIGHT = 400;

    private OpenDocument document;
    private OpenDocument place;
    private MachineCanvas canvas;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        document = MachineFixtures.circuitWithMachines(1);
        place = document.openBody(MachineFixtures.DEFINITION_ID,
                Optional.of(MachineFixtures.copies(document).get(0)));
        canvas = new MachineCanvas(place, MachineFixtures.DEFINITION_ID, new MachineSelection(),
                (snapshot, instancePath) -> Optional.empty(), () -> ColorScheme.LIGHT);
        canvas.setSize(WIDTH, HEIGHT);
    }

    @AfterEach
    void close() {
        canvas.dispose();
        place.close();
        document.close();
    }

    private Rectangle2D diagramOnScreen() {
        return canvas.viewport().documentTransform()
                .createTransformedShape(MachineElementBounds.ofDiagram(MachineFixtures.detector()).orElseThrow())
                .getBounds2D();
    }

    private void middleDrag(int toX, int toY) {
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON2_DOWN_MASK, 400,
                200, 1, false, MouseEvent.BUTTON2));
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_DRAGGED, 0, InputEvent.BUTTON2_DOWN_MASK, toX,
                toY, 0, false, MouseEvent.BUTTON2));
        canvas.dispatchEvent(new MouseEvent(canvas, MouseEvent.MOUSE_RELEASED, 0, 0, toX, toY, 1, false,
                MouseEvent.BUTTON2));
    }

    @Test
    void aDragFarAwayLeavesAQuarterOfTheViewOfTheDiagramInSight() {
        middleDrag(10_400, 200);
        assertThat(diagramOnScreen().getMinX()).isCloseTo(WIDTH - WIDTH / 4.0, within(0.001));

        middleDrag(-10_000, 200);
        assertThat(diagramOnScreen().getMaxX()).isCloseTo(WIDTH / 4.0, within(0.001));
    }

    @Test
    void theWheelFarDownLeavesPartOfTheDiagramInSight() {
        canvas.dispatchEvent(new MouseWheelEvent(canvas, MouseEvent.MOUSE_WHEEL, 0, 0, 400, 200, 400, 200, 0,
                false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 1, 500));

        Rectangle2D diagram = diagramOnScreen();
        double inSight = Math.min(diagram.getMaxY(), HEIGHT) - Math.max(diagram.getMinY(), 0);
        assertThat(inSight).isCloseTo(Math.min(diagram.getHeight(), HEIGHT / 4.0), within(0.001));
    }
}
