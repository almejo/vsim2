package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.memory.MemoryContents;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * A mirrored RAM or ROM keeps its content table, its title and its fold toggle upright and readable, and the table
 * stays in the part's own frame, so it follows the mirror like the pins do (espejar-piezas T5).
 */
class MirroredMemoryTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final GridPoint POSITION = new GridPoint(16, 16);
    private static final Map<String, Object> WITH_CONTENT = Map.of(MemoryTypes.CONTENTS,
            MemoryContents.empty().with(0, 0x5A).with(1, 0xC3).with(2, 0x7E).encode());
    private static final Map<String, Object> FOLDED = Map.of(MemoryTypes.CONTENTS,
            MemoryContents.empty().with(0, 0x5A).encode(), MemoryTypes.SHOW_CONTENTS, MemoryTypes.SHOW_CONTENTS_NO);

    private static ComponentType memory(String typeId, Map<String, Object> parameters) {
        return StandardComponentTypes.registry().require(typeId).specializedFor(parameters);
    }

    @Test
    void aRamAndARomWithContentDrawNoMirroredTextInAnyOrientation() {
        for (String typeId : List.of(StandardComponentTypes.RAM, StandardComponentTypes.ROM)) {
            int texts = MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS,
                    StandardComponentTypes.registry().require(typeId), WITH_CONTENT, VisibleState.NONE);
            assertThat(texts).as("%s writes its title, table and pin names", typeId).isPositive();
        }
    }

    @Test
    void aFoldedRamDrawsNoMirroredTextEither() {
        int texts = MirroredPainting.assertTextsReadableInEveryOrientation(PAINTERS,
                StandardComponentTypes.registry().require(StandardComponentTypes.RAM), FOLDED, VisibleState.NONE);

        assertThat(texts).isPositive();
    }

    @Test
    void theTableRowsReadTopToBottomOnScreenAndMirroringDoesNotMoveTheTableInThePartsFrame() throws Exception {
        ComponentType ram = memory(StandardComponentTypes.RAM, WITH_CONTENT);
        for (Orientation orientation : Orientation.all()) {
            List<Point2D> local = tableAnchors(ram, orientation);
            if (orientation.rotation().quarterTurns() % 2 != 0) {
                assertThat(local).as("a sideways memory is always folded, at %s", orientation).isEmpty();
                continue;
            }
            assertThat(local).as("three rows at %s", orientation).hasSize(3);
            List<Point2D> onScreen = tableAnchorsOnScreen(ram, orientation);
            assertThat(onScreen.get(0).getY()).as("row 0 above row 1 at %s", orientation)
                    .isLessThan(onScreen.get(1).getY());
            assertThat(onScreen.get(1).getY()).as("row 1 above row 2 at %s", orientation)
                    .isLessThan(onScreen.get(2).getY());
            List<Point2D> unmirrored = tableAnchors(ram, new Orientation(orientation.rotation(), false));
            for (int row = 0; row < local.size(); row++) {
                assertThat(local.get(row).getY()).as("row %d y at %s", row, orientation)
                        .isCloseTo(unmirrored.get(row).getY(), within(0.01));
            }
        }
    }

    @Test
    void theFoldToggleIsDrawnWhereItsHitAreaIsInEveryEvenOrientation() {
        ComponentType unfolded = memory(StandardComponentTypes.RAM, WITH_CONTENT);
        ComponentType folded = memory(StandardComponentTypes.RAM, FOLDED);
        for (Orientation orientation : Orientation.all()) {
            if (orientation.rotation().quarterTurns() % 2 != 0) {
                continue;
            }
            Component component = unfolded.newComponent(new ElementId("ram"), POSITION, orientation, WITH_CONTENT,
                    "");
            BufferedImage shown = drawn(unfolded, orientation, WITH_CONTENT);
            BufferedImage hidden = drawn(folded, orientation, FOLDED);
            Rectangle2D titleBar = PartTransform.placement(unfolded, component)
                    .createTransformedShape(MemoryPainter.titleBar(unfolded)).getBounds2D();
            int differences = 0;
            for (int pixelX = 0; pixelX < shown.getWidth(); pixelX++) {
                for (int pixelY = (int) titleBar.getMinY(); pixelY < titleBar.getMaxY(); pixelY++) {
                    if (shown.getRGB(pixelX, pixelY) != hidden.getRGB(pixelX, pixelY)) {
                        differences++;
                        Point2D grid = new Point2D.Double((pixelX + 0.5) / GridPoint.PIXELS_PER_UNIT,
                                (pixelY + 0.5) / GridPoint.PIXELS_PER_UNIT);
                        assertThat(MemoryPainter.isOnFoldToggle(unfolded, component, grid))
                                .as("the toggle changes pixel (%d, %d) at %s", pixelX, pixelY, orientation).isTrue();
                    }
                }
            }
            assertThat(differences).as("the toggle glyph changes at %s", orientation).isPositive();
        }
    }

    private static BufferedImage drawn(ComponentType type, Orientation orientation, Map<String, Object> parameters) {
        Component component = type.newComponent(new ElementId("ram"), POSITION, orientation, parameters, "");
        BufferedImage image = PaintersTest.blankImage(400, 400);
        Graphics2D graphics = image.createGraphics();
        ComponentDrawing.paint(graphics, type, component, VisibleState.NONE, ColorScheme.LIGHT, PAINTERS);
        graphics.dispose();
        return image;
    }

    private static List<Point2D> tableAnchorsOnScreen(ComponentType type, Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, type, WITH_CONTENT, VisibleState.NONE, orientation).glyphRuns()
                .stream().filter(run -> run.text().matches("5A|C3|7E")).map(GlyphRecordingGraphics.GlyphRun::anchor)
                .toList();
    }

    /** Where, in the part's own frame, the text of each content row is anchored. */
    private static List<Point2D> tableAnchors(ComponentType type, Orientation orientation)
            throws NoninvertibleTransformException {
        Component component = type.newComponent(new ElementId("ram"), POSITION, orientation, WITH_CONTENT, "");
        GlyphRecordingGraphics graphics = MirroredPainting.painted(PAINTERS, type, WITH_CONTENT, VisibleState.NONE,
                orientation);
        AffineTransform toLocal = PartTransform.placement(type, component).createInverse();
        return graphics.glyphRuns().stream().filter(run -> run.text().matches("5A|C3|7E"))
                .map(run -> toLocal.transform(run.anchor(), null)).toList();
    }
}
