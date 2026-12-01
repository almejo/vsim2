package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.EditMachineCommand;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateColor;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The read-only viewer draws a machine exactly as its tab does (hand test of hitos 5–7: «es raro dibujarlo de dos
 * maneras, sobre todo cuando tenemos colores»): the same colours, glows, labels and fonts, pixel for pixel.
 */
class MachineDiagramViewerSceneTest {

    private static final int WIDTH = 900;
    private static final int HEIGHT = 600;
    private static final double ZOOM = 1.5;

    private OpenDocument document;
    private OpenDocument place;
    private MachineCanvas canvas;

    /** The detector with a coloured state and a state no arrow reaches (a problem that glows). */
    private static StateMachine colouredWithAProblem() {
        StateMachine detector = MachineFixtures.detector()
                .withState("s1", state -> state.withColor(Optional.of(StateColor.GREEN)));
        List<MachineState> states = new ArrayList<>(detector.states());
        states.add(new MachineState("lost", "Perdido", new DiagramPoint(160, 160), List.of()));
        return detector.withStates(states);
    }

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        document = MachineFixtures.circuitWithMachines(1);
        document.execute(new EditMachineCommand(MachineFixtures.DEFINITION_ID, colouredWithAProblem()));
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

    @Test
    void theViewerPaintsTheSamePixelsAsTheTab() {
        StateMachine machine = colouredWithAProblem();
        assertThat(MachineChecks.check(machine)).as("the machine has a problem to glow").isNotEmpty();
        MachineDiagramViewer viewer = new MachineDiagramViewer(() -> ColorScheme.LIGHT, machine);
        viewer.setSize(WIDTH, HEIGHT);
        viewer.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12)); // no look and feel installs one off screen
        canvas.viewport().showAt(ZOOM, 20, 8, WIDTH, HEIGHT);
        viewer.viewport().showAt(ZOOM, 20, 8, WIDTH, HEIGHT);

        BufferedImage tab = paint(canvas);
        BufferedImage shown = paint(viewer);

        // the diagram's room only: the tab's type chips and the viewer's hint line are each one's own chrome
        Rectangle diagram = canvas.viewport().documentTransform()
                .createTransformedShape(MachineElementBounds.ofDiagram(machine).orElseThrow()).getBounds();
        Rectangle compared = diagram.intersection(new Rectangle(0, 0, WIDTH, HEIGHT));
        assertThat(compared.isEmpty()).isFalse();
        int different = 0;
        for (int x = compared.x; x < compared.getMaxX(); x++) {
            for (int y = compared.y; y < compared.getMaxY(); y++) {
                if (tab.getRGB(x, y) != shown.getRGB(x, y)) {
                    different++;
                }
            }
        }
        assertThat(different).as("pixels that differ in %s", compared).isZero();
    }

    private static BufferedImage paint(JComponent component) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            component.paint(graphics);
        } finally {
            graphics.dispose();
        }
        return image;
    }
}
