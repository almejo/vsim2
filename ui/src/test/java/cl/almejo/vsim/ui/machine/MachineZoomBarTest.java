package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.panels.ZoomScale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The small «− NN % + ⤢» bar in a corner of every read-only diagram (the Moore ⇄ Mealy previews, the steps of
 * «Convertir a circuito», «¿Qué máquina es?»): the zoom is visible and can be changed without knowing the gestures.
 */
class MachineZoomBarTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static StateMachine wideMachine() {
        StateMachine detector = MachineFixtures.detector();
        List<MachineState> states = new ArrayList<>(detector.states());
        states.add(new MachineState("far", "Falla", new DiagramPoint(1000, 0), List.of()));
        return detector.withStates(states);
    }

    private static MachineDiagramViewer viewer(StateMachine machine) {
        MachineDiagramViewer viewer = new MachineDiagramViewer(() -> ColorScheme.LIGHT, machine);
        viewer.setSize(420, 240);
        return viewer;
    }

    @Test
    void everyViewerHasTheBarInItsTopRightCorner() {
        MachineDiagramViewer viewer = viewer(MachineFixtures.detector());

        MachineZoomBar bar = viewer.zoomBar();
        assertThat(bar.getParent()).isSameAs(viewer);
        Rectangle bounds = bar.getBounds();
        assertThat(bounds.width).isPositive();
        assertThat(bounds.height).isPositive();
        assertThat(new Rectangle(0, 0, 420, 240).contains(bounds)).isTrue();
        assertThat(bounds.x + bounds.width).isGreaterThan(420 - 20);
        assertThat(bounds.y).isLessThan(20);
    }

    @Test
    void theBarFollowsTheViewerWhenItIsResized() {
        MachineDiagramViewer viewer = viewer(MachineFixtures.detector());

        viewer.setSize(800, 500);

        Rectangle bounds = viewer.zoomBar().getBounds();
        assertThat(bounds.x + bounds.width).isGreaterThan(800 - 20).isLessThanOrEqualTo(800);
    }

    @Test
    void theButtonsZoomAndThePercentageFollows() {
        MachineDiagramViewer viewer = viewer(wideMachine());
        MachineZoomBar bar = viewer.zoomBar();
        double opening = viewer.viewport().zoom();
        assertThat(bar.percentText()).isEqualTo(Messages.format("zoom.percent", ZoomScale.percent(opening)));

        bar.zoomInButton().doClick(0);
        assertThat(viewer.viewport().zoom()).isGreaterThan(opening);
        assertThat(bar.percentText()).isEqualTo(Messages.format("zoom.percent",
                ZoomScale.percent(viewer.viewport().zoom())));

        bar.zoomOutButton().doClick(0);
        bar.zoomOutButton().doClick(0);
        assertThat(viewer.viewport().zoom()).isLessThan(opening);
    }

    @Test
    void theFitButtonShowsTheWholeDiagram() {
        MachineDiagramViewer viewer = viewer(wideMachine());
        viewer.zoomBar().zoomInButton().doClick(0);
        viewer.zoomBar().zoomInButton().doClick(0);

        viewer.zoomBar().fitButton().doClick(0);

        Rectangle2D onScreen = viewer.viewport().documentTransform()
                .createTransformedShape(MachineElementBounds.ofDiagram(viewer.machine()).orElseThrow()).getBounds2D();
        assertThat(new Rectangle2D.Double(0, 0, 420, 240).contains(onScreen)).as("%s", onScreen).isTrue();
    }

    @Test
    void theButtonsSayWhatTheyDoAndLeaveTheKeyboardOnTheDiagram() {
        MachineZoomBar bar = viewer(MachineFixtures.detector()).zoomBar();

        for (JButton button : List.of(bar.zoomOutButton(), bar.zoomInButton(), bar.fitButton())) {
            assertThat(button.getToolTipText()).isNotBlank();
            assertThat(button.getAccessibleContext().getAccessibleName()).isNotBlank();
            assertThat(button.isFocusable()).isFalse();
        }
        assertThat(bar.zoomOutButton().getToolTipText()).isEqualTo(Messages.text("machine.viewer.zoomOut"));
        assertThat(bar.zoomInButton().getToolTipText()).isEqualTo(Messages.text("machine.viewer.zoomIn"));
        assertThat(bar.fitButton().getToolTipText()).isEqualTo(Messages.text("machine.viewer.fitAll"));
    }
}
