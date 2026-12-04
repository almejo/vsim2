package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineKindChange;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.Test;

import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The before and after of the Moore ⇄ Mealy preview move together: zooming or dragging one does the same to the other
 * (the same zoom and the same point of the diagram in the middle), so the same part of both is compared.
 */
class MachineViewersTogetherTest {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 200;

    private static StateMachine wideMachine() {
        StateMachine detector = MachineFixtures.detector();
        List<MachineState> states = new ArrayList<>(detector.states());
        states.add(new MachineState("far", "Falla", new DiagramPoint(800, 0), List.of()));
        return detector.withStates(states);
    }

    private static List<MachineMiniature> pair() {
        KindChangePreview preview = MachineKindChange.toMealy(wideMachine());
        MachineMiniature before = new MachineMiniature(preview.original(), () -> ColorScheme.LIGHT);
        MachineMiniature after = new MachineMiniature(preview.result(), () -> ColorScheme.LIGHT);
        MachineDiagramViewer.moveTogether(before, after);
        before.setSize(WIDTH, HEIGHT);
        after.setSize(WIDTH, HEIGHT);
        return List.of(before, after);
    }

    private static Point2D centre(MachineDiagramViewer viewer) {
        return viewer.viewport().screenToGrid(viewer.getWidth() / 2.0, viewer.getHeight() / 2.0);
    }

    private static void assertSameView(MachineDiagramViewer one, MachineDiagramViewer other) {
        assertThat(other.viewport().zoom()).isCloseTo(one.viewport().zoom(), within(1e-9));
        assertThat(centre(other).distance(centre(one))).isLessThan(1e-6);
    }

    private static void ctrlWheel(MachineDiagramViewer viewer) {
        viewer.dispatchEvent(new MouseWheelEvent(viewer, MouseEvent.MOUSE_WHEEL, 0, InputEvent.CTRL_DOWN_MASK, 60, 80,
                60, 80, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -1, -3));
    }

    private static void leftDrag(MachineDiagramViewer viewer, int fromX, int toX) {
        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON1_DOWN_MASK, fromX,
                100, 1, false, MouseEvent.BUTTON1));
        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_DRAGGED, 0, InputEvent.BUTTON1_DOWN_MASK, toX,
                100, 0, false, MouseEvent.BUTTON1));
        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_RELEASED, 0, 0, toX, 100, 1, false,
                MouseEvent.BUTTON1));
    }

    @Test
    void bothOpenAtTheSameZoomOnTheSamePointShowingBothDiagramsWhole() {
        List<MachineMiniature> pair = pair();

        assertSameView(pair.get(0), pair.get(1));
        for (MachineMiniature miniature : pair) {
            Rectangle2D onScreen = miniature.viewport().documentTransform()
                    .createTransformedShape(MachineElementBounds.ofDiagram(miniature.machine()).orElseThrow())
                    .getBounds2D();
            assertThat(new Rectangle2D.Double(0, 0, WIDTH, HEIGHT).contains(onScreen)).as("%s", onScreen).isTrue();
        }
    }

    @Test
    void zoomingOneZoomsTheOther() {
        List<MachineMiniature> pair = pair();
        double opening = pair.get(1).viewport().zoom();

        ctrlWheel(pair.get(0));

        assertThat(pair.get(1).viewport().zoom()).isGreaterThan(opening);
        assertSameView(pair.get(0), pair.get(1));
    }

    @Test
    void draggingOneMovesTheOther() {
        List<MachineMiniature> pair = pair();
        for (int click = 0; click < 3; click++) {
            pair.get(1).zoomBar().zoomInButton().doClick(0);
        }
        Point2D before = centre(pair.get(0));

        leftDrag(pair.get(1), 200, 140);

        assertThat(centre(pair.get(0)).distance(before)).isGreaterThan(1);
        assertSameView(pair.get(0), pair.get(1));
    }

    @Test
    void seeingAllOnOneShowsBothWholeAgain() {
        List<MachineMiniature> pair = pair();
        double opening = pair.get(0).viewport().zoom();
        pair.get(0).zoomBar().zoomInButton().doClick(0);
        pair.get(0).zoomBar().zoomInButton().doClick(0);

        pair.get(1).zoomBar().fitButton().doClick(0);

        assertThat(pair.get(0).viewport().zoom()).isCloseTo(opening, within(1e-9));
        assertSameView(pair.get(0), pair.get(1));
    }

    @Test
    void aMiniatureOpensWholeEvenBelowTheReadableFloor() {
        MachineMiniature miniature = new MachineMiniature(wideMachine(), () -> ColorScheme.LIGHT);
        miniature.setSize(WIDTH, HEIGHT);

        assertThat(miniature.viewport().zoom()).isLessThan(MachineDiagramViewer.READABLE_FLOOR);
        Rectangle2D onScreen = miniature.viewport().documentTransform()
                .createTransformedShape(MachineElementBounds.ofDiagram(miniature.machine()).orElseThrow())
                .getBounds2D();
        assertThat(new Rectangle2D.Double(0, 0, WIDTH, HEIGHT).contains(onScreen)).as("%s", onScreen).isTrue();
    }

    @Test
    void aViewerAloneMovesAlone() {
        MachineDiagramViewer one = new MachineDiagramViewer(() -> ColorScheme.LIGHT, wideMachine());
        MachineDiagramViewer other = new MachineDiagramViewer(() -> ColorScheme.LIGHT, wideMachine());
        one.setSize(WIDTH, HEIGHT);
        other.setSize(WIDTH, HEIGHT);
        double opening = other.viewport().zoom();

        one.zoomBar().zoomInButton().doClick(0);

        assertThat(other.viewport().zoom()).isEqualTo(opening);
    }
}
