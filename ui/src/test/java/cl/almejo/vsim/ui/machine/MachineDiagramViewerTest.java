package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.Test;

import javax.swing.KeyStroke;
import java.awt.Cursor;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** The read-only diagram of the conversion steps, the miniatures and the inference preview: it zooms like the tab. */
class MachineDiagramViewerTest {

    private static StateMachine machineWithStateAt(double x) {
        StateMachine detector = MachineFixtures.detector();
        List<MachineState> states = new ArrayList<>(detector.states());
        states.add(new MachineState("far", "Falla", new DiagramPoint(x, 0), List.of()));
        return detector.withStates(states);
    }

    /** States far on every side of the initial one: the view can centre on it without leaving empty room. */
    private static StateMachine machineAroundTheInitialState() {
        StateMachine detector = MachineFixtures.detector();
        List<MachineState> states = new ArrayList<>(detector.states());
        states.add(new MachineState("west", "Oeste", new DiagramPoint(-1000, 0), List.of()));
        states.add(new MachineState("east", "Este", new DiagramPoint(1000, 0), List.of()));
        states.add(new MachineState("north", "Norte", new DiagramPoint(0, -1000), List.of()));
        states.add(new MachineState("south", "Sur", new DiagramPoint(0, 1000), List.of()));
        return detector.withStates(states);
    }

    /** Where the whole diagram of {@code viewer} is on its screen. */
    private static Rectangle2D onScreen(MachineDiagramViewer viewer) {
        return viewer.viewport().documentTransform()
                .createTransformedShape(MachineElementBounds.ofDiagram(viewer.machine()).orElseThrow())
                .getBounds2D();
    }

    private static void leftDrag(MachineDiagramViewer viewer, int fromX, int fromY, int toX, int toY) {
        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_PRESSED, 0, InputEvent.BUTTON1_DOWN_MASK, fromX,
                fromY, 1, false, MouseEvent.BUTTON1));
        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_DRAGGED, 0, InputEvent.BUTTON1_DOWN_MASK, toX,
                toY, 0, false, MouseEvent.BUTTON1));
        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_RELEASED, 0, 0, toX, toY, 1, false,
                MouseEvent.BUTTON1));
    }

    private static MouseWheelEvent wheel(MachineDiagramViewer viewer, int modifiers, double rotation) {
        return new MouseWheelEvent(viewer, MouseEvent.MOUSE_WHEEL, 0, modifiers, 100, 100, 100, 100, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, (int) Math.signum(rotation), rotation);
    }

    private static MachineDiagramViewer viewer(StateMachine machine) {
        MachineDiagramViewer viewer = new MachineDiagramViewer(() -> ColorScheme.LIGHT, machine);
        viewer.setSize(420, 240);
        return viewer;
    }

    private static MouseWheelEvent ctrlWheel(MachineDiagramViewer viewer, int x, int y, double rotation) {
        return new MouseWheelEvent(viewer, MouseEvent.MOUSE_WHEEL, 0, InputEvent.CTRL_DOWN_MASK, x, y, x, y, 0,
                false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, (int) Math.signum(rotation), rotation);
    }

    private static void press(MachineDiagramViewer viewer, KeyStroke key) {
        Object name = viewer.getInputMap(MachineDiagramViewer.WHEN_FOCUSED).get(key);
        assertThat(name).as("binding of %s", key).isNotNull();
        viewer.getActionMap().get(name).actionPerformed(new ActionEvent(viewer, ActionEvent.ACTION_PERFORMED, ""));
    }

    @Test
    void aSmallDiagramOpensAtItsOwnSizeNeverBigger() {
        MachineDiagramViewer viewer = viewer(MachineFixtures.detector());
        viewer.setSize(1200, 700);

        assertThat(viewer.viewport().zoom()).isEqualTo(1.0);
    }

    @Test
    void aDiagramThatWouldShrinkBelowTheReadableFloorOpensAtTheFloorOnTheInitialState() {
        StateMachine machine = machineAroundTheInitialState();
        MachineDiagramViewer viewer = viewer(machine);

        assertThat(viewer.viewport().zoom()).isEqualTo(MachineDiagramViewer.READABLE_FLOOR);
        MachineState initial = machine.state(machine.initialStateId().orElseThrow()).orElseThrow();
        Point2D screen = viewer.viewport().documentTransform()
                .transform(new Point2D.Double(initial.position().x(), initial.position().y()), null);
        assertThat(screen.getX()).isCloseTo(210, within(1.0));
        assertThat(screen.getY()).isCloseTo(120, within(1.0));
    }

    @Test
    void theWheelWithCtrlZoomsAroundThePointer() {
        MachineDiagramViewer viewer = viewer(machineAroundTheInitialState());
        Point2D before = viewer.viewport().screenToGrid(100, 100);

        viewer.dispatchEvent(ctrlWheel(viewer, 100, 100, -3));

        assertThat(viewer.viewport().zoom()).isGreaterThan(MachineDiagramViewer.READABLE_FLOOR);
        assertThat(viewer.viewport().screenToGrid(100, 100).distance(before)).isLessThan(0.001);
    }

    @Test
    void aDoubleClickShowsEverything() {
        MachineDiagramViewer viewer = viewer(machineWithStateAt(1000));
        viewer.dispatchEvent(ctrlWheel(viewer, 100, 100, -3));

        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_CLICKED, 0, 0, 50, 50, 2, false,
                MouseEvent.BUTTON1));

        assertThat(viewer.viewport().zoom()).isLessThan(MachineDiagramViewer.READABLE_FLOOR);
        double rightEdge = 1000 / (double) GridPoint.PIXELS_PER_UNIT + 10;
        assertThat(viewer.viewport().gridToScreen(-10, 0).getX()).isGreaterThanOrEqualTo(0);
        assertThat(viewer.viewport().gridToScreen(rightEdge, 0).getX()).isLessThanOrEqualTo(420);
    }

    @Test
    void aLeftDragPansAndNothingCanBeEdited() {
        StateMachine machine = machineAroundTheInitialState();
        MachineDiagramViewer viewer = viewer(machine);
        Point2D before = viewer.viewport().gridToScreen(0, 0);

        leftDrag(viewer, 200, 100, 230, 90);

        Point2D after = viewer.viewport().gridToScreen(0, 0);
        assertThat(after.getX() - before.getX()).isCloseTo(30, within(0.001));
        assertThat(after.getY() - before.getY()).isCloseTo(-10, within(0.001));
        assertThat(viewer.machine()).isSameAs(machine);
    }

    @Test
    void anInitialStateAtTheDiagramsEdgeOpensWithNoEmptyRoomBesideTheDiagram() {
        MachineDiagramViewer viewer = viewer(machineWithStateAt(1000));

        assertThat(viewer.viewport().zoom()).isEqualTo(MachineDiagramViewer.READABLE_FLOOR);
        assertThat(onScreen(viewer).getMinX()).isCloseTo(MachineDiagramViewer.PAN_MARGIN, within(0.001));
    }

    @Test
    void aDragCannotTakeTheDiagramOutOfTheView() {
        MachineDiagramViewer viewer = viewer(machineWithStateAt(1000));

        leftDrag(viewer, 200, 120, 5200, 120);
        assertThat(onScreen(viewer).getMinX()).isCloseTo(MachineDiagramViewer.PAN_MARGIN, within(0.001));

        leftDrag(viewer, 200, 120, -5000, 120);
        assertThat(onScreen(viewer).getMaxX()).isCloseTo(420 - MachineDiagramViewer.PAN_MARGIN, within(0.001));
    }

    @Test
    void aDiagramThatFitsCannotBeMovedAndStaysInTheMiddle() {
        MachineDiagramViewer viewer = viewer(MachineFixtures.detector());
        Point2D before = viewer.viewport().gridToScreen(0, 0);

        leftDrag(viewer, 200, 120, 400, 220);
        viewer.dispatchEvent(wheel(viewer, 0, 30));

        assertThat(viewer.viewport().gridToScreen(0, 0).distance(before)).isLessThan(0.001);
        assertThat(onScreen(viewer).getCenterX()).isCloseTo(210, within(0.001));
        assertThat(onScreen(viewer).getCenterY()).isCloseTo(120, within(0.001));
    }

    @Test
    void theWheelCannotScrollTheDiagramAway() {
        MachineDiagramViewer viewer = viewer(machineWithStateAt(1000));

        viewer.dispatchEvent(wheel(viewer, InputEvent.SHIFT_DOWN_MASK, 300));
        assertThat(onScreen(viewer).getMaxX()).isCloseTo(420 - MachineDiagramViewer.PAN_MARGIN, within(0.001));

        viewer.dispatchEvent(wheel(viewer, 0, 300));
        assertThat(onScreen(viewer).getCenterY()).isCloseTo(120, within(0.001));
    }

    @Test
    void theMoveCursorShowsOnlyWhileThereIsSomethingToPan() {
        MachineDiagramViewer viewer = viewer(MachineFixtures.detector());
        assertThat(viewer.getCursor().getType()).isEqualTo(Cursor.DEFAULT_CURSOR);

        viewer.dispatchEvent(ctrlWheel(viewer, 210, 120, -5));
        assertThat(viewer.getCursor().getType()).isEqualTo(Cursor.MOVE_CURSOR);

        viewer.dispatchEvent(new MouseEvent(viewer, MouseEvent.MOUSE_CLICKED, 0, 0, 50, 50, 2, false,
                MouseEvent.BUTTON1));
        assertThat(viewer.getCursor().getType()).isEqualTo(Cursor.DEFAULT_CURSOR);
    }

    @Test
    void thePlusMinusAndZeroKeysZoomAndShowEverything() {
        MachineDiagramViewer viewer = viewer(machineWithStateAt(1000));
        double opening = viewer.viewport().zoom();

        press(viewer, KeyStroke.getKeyStroke('+'));
        assertThat(viewer.viewport().zoom()).isGreaterThan(opening);
        press(viewer, KeyStroke.getKeyStroke('-'));
        press(viewer, KeyStroke.getKeyStroke('-'));
        assertThat(viewer.viewport().zoom()).isLessThan(opening);
        press(viewer, KeyStroke.getKeyStroke('0'));
        assertThat(viewer.viewport().zoom()).isLessThan(MachineDiagramViewer.READABLE_FLOOR);
        assertThat(viewer.isFocusable()).isTrue();
    }

    @Test
    void theHintExplainsTheGesturesAndIsTheTooltip() {
        assertThat(Messages.text("machine.viewer.hint")).contains("Ctrl").contains("doble clic");
        assertThat(viewer(MachineFixtures.detector()).getToolTipText()).isEqualTo(Messages.text("machine.viewer.hint"));
    }

    @Test
    void theMiniatureFollowsTheInterfaceSize() {
        MachineMiniature miniature = new MachineMiniature(MachineFixtures.detector(), () -> ColorScheme.LIGHT);

        java.awt.Dimension size = miniature.getPreferredSize();
        assertThat(size.width).isBetween(UIScale.scale(MachineMiniature.MINIMUM_WIDTH),
                UIScale.scale(MachineMiniature.MAXIMUM_WIDTH));
        assertThat(size.height).isBetween(UIScale.scale(MachineMiniature.MINIMUM_HEIGHT),
                UIScale.scale(MachineMiniature.MAXIMUM_HEIGHT));
        assertThat(miniature.getToolTipText()).as("its gestures go in a line under it").isNull();
    }
}
