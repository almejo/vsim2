package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.ui.paint.ConstantPainter;
import cl.almejo.vsim.ui.paint.MemoryPainter;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The places inside a part that a click uses (a RAM's fold square, a push button's cap, a constant's value box) are
 * where a mirrored part draws them (espejar-piezas T3).
 */
class MirroredHitAreasTest {

    private static final GridPoint POSITION = new GridPoint(10, 10);
    private static final double STEP = 0.125;
    private static final double TOLERANCE = 1e-9;

    private static ComponentType standard(String typeId) {
        return StandardComponentTypes.registry().require(typeId);
    }

    private static Component placed(ComponentType type, Orientation orientation) {
        return type.newComponent(new ElementId("part"), POSITION, orientation, Map.of(), "");
    }

    /** Every point of the part's box, {@link #STEP} apart, in document grid units. */
    private static List<Point2D> pointsOf(Bounds box) {
        List<Point2D> points = new ArrayList<>();
        for (double x = box.x(); x <= box.maximumX(); x += STEP) {
            for (double y = box.y(); y <= box.maximumY(); y += STEP) {
                points.add(new Point2D.Double(x, y));
            }
        }
        return points;
    }

    @Test
    void aMirroredMemorysFoldSquareIsHitWhereTheUnmirroredOneIsBecauseItsTitleBarIsDrawnUpright() {
        ComponentType ram = standard(StandardComponentTypes.RAM);
        for (Rotation rotation : List.of(Rotation.R0, Rotation.R180)) {
            Component plain = placed(ram, Orientation.of(rotation));
            Component mirrored = placed(ram, new Orientation(rotation, true));
            List<Point2D> square = pointsOf(ram.bounds(plain)).stream()
                    .filter(point -> MemoryPainter.isOnFoldToggle(ram, plain, point)).toList();
            assertThat(square).as("the fold square at %s", rotation).isNotEmpty();

            for (Point2D point : pointsOf(ram.bounds(mirrored))) {
                assertThat(MemoryPainter.isOnFoldToggle(ram, mirrored, point))
                        .as("mirrored at %s, point %s", rotation, point)
                        .isEqualTo(square.contains(point));
            }
        }
    }

    @Test
    void aMirroredMemoryTurnedAQuarterHasNoFoldSquare() {
        ComponentType ram = standard(StandardComponentTypes.RAM);
        for (Rotation rotation : List.of(Rotation.R90, Rotation.R270)) {
            Component mirrored = placed(ram, new Orientation(rotation, true));
            assertThat(pointsOf(ram.bounds(mirrored)))
                    .noneMatch(point -> MemoryPainter.isOnFoldToggle(ram, mirrored, point));
        }
    }

    @Test
    void aMirroredPushButtonIsPressedOnItsCapAndNotOnItsGripOrLead() {
        ComponentType button = standard(StandardComponentTypes.PUSH_BUTTON);
        for (Orientation orientation : Orientation.all()) {
            Component component = placed(button, orientation);
            Bounds box = button.bounds(component);
            for (Point2D point : pointsOf(box)) {
                // the cap is the middle two units of the four along the part, whichever way it is mirrored
                double along = orientation.rotation().quarterTurns() % 2 == 0 ? point.getX() - box.x()
                        : point.getY() - box.y();
                boolean onCap = along >= 1 && along <= 3;
                assertThat(SelectTool.onPushButtonCap(button, component, point))
                        .as("%s at %s", orientation, point).isEqualTo(onCap);
            }
        }
    }

    @Test
    void aMirroredConstantsValueBoxIsTheUnmirroredOneReflectedInsideThePart() {
        ComponentType constant = standard(StandardComponentTypes.CONSTANT);
        for (Rotation rotation : Rotation.values()) {
            Component plain = placed(constant, Orientation.of(rotation));
            Component mirrored = placed(constant, new Orientation(rotation, true));
            Rectangle2D box = ConstantPainter.valueBox(constant, plain);
            Bounds part = constant.bounds(plain);
            double unit = GridPoint.PIXELS_PER_UNIT;
            double centreX = (part.x() + part.width() / 2.0) * unit;
            double centreY = (part.y() + part.height() / 2.0) * unit;
            // a mirror flips the part along its own x axis: across the screen's x when upright, its y when turned
            Rectangle2D expected = rotation.quarterTurns() % 2 == 0
                    ? new Rectangle2D.Double(2 * centreX - box.getMaxX(), box.getY(), box.getWidth(), box.getHeight())
                    : new Rectangle2D.Double(box.getX(), 2 * centreY - box.getMaxY(), box.getWidth(),
                    box.getHeight());

            Rectangle2D actual = ConstantPainter.valueBox(constant, mirrored);

            assertThat(actual.getX()).as("x at %s", rotation).isCloseTo(expected.getX(), within(TOLERANCE));
            assertThat(actual.getY()).as("y at %s", rotation).isCloseTo(expected.getY(), within(TOLERANCE));
            assertThat(actual.getWidth()).as("width at %s", rotation).isCloseTo(expected.getWidth(), within(TOLERANCE));
            assertThat(actual.getHeight()).as("height at %s", rotation)
                    .isCloseTo(expected.getHeight(), within(TOLERANCE));
        }
    }

}
