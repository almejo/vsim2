package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The machine tab, the read-only viewers and the exported picture draw a diagram through one painter
 * ({@link MachineScenePainter}), so a change to the tab's drawing shows in all of them (the user, hand test of hitos
 * 5–7): no view has drawing code of its own for states, arrows, notes or texts; what differs is the {@code Scene} each
 * one gives.
 */
class MachineSceneSharedTest {

    private static final Path SOURCES = Path.of("src/main/java/cl/almejo/vsim/ui/machine");
    /** The calls that draw a part of the scene: only the scene painter makes them. */
    private static final List<String> SCENE_PARTS = List.of("MachineDiagramPainter.paint(",
            "MachineNotePainting.paint(", "MachineTextPainting.paint(");
    /** The views that only show a diagram: they draw nothing of it themselves. */
    private static final List<String> READ_ONLY_VIEWS = List.of("MachineDiagramViewer.java",
            "MachineInferencePreview.java", "MachineMiniature.java", "MachineDiagramPicture.java");
    /** Where the diagram's origin goes in the test image. */
    private static final int OFFSET = 100;
    private static final int BACKGROUND = ColorScheme.LIGHT.background().getRGB();

    private static String source(String fileName) {
        try {
            return Files.readString(SOURCES.resolve(fileName));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @Test
    void onlyTheScenePainterDrawsTheScenesParts() {
        for (String fileName : List.of("MachineCanvas.java", "MachineDiagramViewer.java",
                "MachineInferencePreview.java", "MachineMiniature.java", "MachineDiagramPicture.java")) {
            for (String part : SCENE_PARTS) {
                assertThat(source(fileName)).as("%s calls %s", fileName, part).doesNotContain(part);
            }
        }
        for (String part : SCENE_PARTS) {
            assertThat(source("MachineScenePainter.java")).contains(part);
        }
    }

    @Test
    void theReadOnlyViewsHaveNoDrawingOfTheirOwn() {
        for (String fileName : READ_ONLY_VIEWS) {
            assertThat(source(fileName)).as(fileName).doesNotContain(".draw(").doesNotContain(".fill(")
                    .doesNotContain("BasicStroke").doesNotContain("paintOver");
        }
    }

    @Test
    void theInferencePreviewDashesItsUnreachableStatesThroughTheScenePainter() {
        StateMachine detector = MachineFixtures.detector();
        List<MachineState> states = new ArrayList<>(detector.states());
        states.add(new MachineState("lost", "Perdido", new DiagramPoint(160, 160), List.of()));
        StateMachine machine = detector.withStates(states);
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine);
        MachineScenePainter.Scene solid = MachineScenePainter.Scene.readOnly(machine, geometry, MachineGlows.NONE, 1.0);

        int solidInk = inkAround(paint(solid), geometry, "lost");
        int dashedInk = inkAround(paint(solid.withDashedStates(Set.of("lost"))), geometry, "lost");

        // the dashed outline leaves gaps the solid one does not, and is still there
        assertThat(dashedInk).isLessThan(solidInk * 9 / 10).isGreaterThan(solidInk / 4);
    }

    /** How many points on the circle of {@code stateId} are not the background in {@code image}. */
    private static int inkAround(BufferedImage image, MachineDiagramGeometry geometry, String stateId) {
        Point2D centre = geometry.centre(stateId);
        double radius = geometry.radius(stateId);
        int ink = 0;
        for (int degree = 0; degree < 360; degree++) {
            double angle = Math.toRadians(degree);
            int x = (int) Math.round(centre.getX() + radius * Math.cos(angle)) + OFFSET;
            int y = (int) Math.round(centre.getY() + radius * Math.sin(angle)) + OFFSET;
            ink += image.getRGB(x, y) == BACKGROUND ? 0 : 1;
        }
        return ink;
    }

    private static BufferedImage paint(MachineScenePainter.Scene scene) {
        BufferedImage image = new BufferedImage(700, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            MachineScenePainter.paintBoard(graphics, 700, 400, ColorScheme.LIGHT);
            graphics.translate(OFFSET, OFFSET);
            MachineScenePainter.paint(graphics, scene, ColorScheme.LIGHT);
        } finally {
            graphics.dispose();
        }
        return image;
    }
}
