package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.pixels.OutOfRange;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;

import static org.assertj.core.api.Assertions.assertThat;

/** Which pixel of a pixel screen, and whether its mark of points outside, is under a point of the circuit. */
class PixelScreenLayoutTest {

    private static final double FULL_SIZE = 8;

    private final PixelScreens screen = PixelScreens.of(64, 32, 1, 4, PixelScreenTypes.INPUT,
            PixelScreenTypes.COORDINATES);

    private Component placed(Rotation rotation) {
        return screen.type().newComponent(new ElementId("p1"), new GridPoint(40, 50), rotation, screen.parameters(),
                "");
    }

    private Point2D gridPoint(Component component, double localX, double localY) {
        return PartTransform.toDocumentGrid(screen.type(), component, new Point2D.Double(localX, localY));
    }

    @Test
    void thePixelUnderAPointInEveryRotation() {
        for (Rotation rotation : Rotation.values()) {
            Component component = placed(rotation);
            assertThat(PixelScreenLayout.pixelAt(screen.type(), component, gridPoint(component, 8 + 2 * 10.5,
                    8 + 2 * 3.5))).as("%s", rotation).contains(new PixelScreenLayout.Pixel(10, 3));
            assertThat(PixelScreenLayout.pixelAt(screen.type(), component, gridPoint(component, 8.1, 8.1)))
                    .contains(new PixelScreenLayout.Pixel(0, 0));
            assertThat(PixelScreenLayout.pixelAt(screen.type(), component, gridPoint(component, 8 + 2 * 64 - 0.1,
                    8 + 2 * 32 - 0.1))).contains(new PixelScreenLayout.Pixel(63, 31));
        }
    }

    @Test
    void thereIsNoPixelOnTheFrame() {
        Component component = placed(Rotation.R0);
        assertThat(PixelScreenLayout.pixelAt(screen.type(), component, gridPoint(component, 7, 20))).isEmpty();
        assertThat(PixelScreenLayout.pixelAt(screen.type(), component, gridPoint(component, 20, 8 + 64.5))).isEmpty();
        assertThat(PixelScreenLayout.pixelAt(screen.type(), component, gridPoint(component, 8 + 128.5, 20)))
                .isEmpty();
    }

    @Test
    void theMarkIsAtTheCornerOnlyWhileThereArePointsOutside() {
        double corner = screen.type().size().width() * 8 - 9;
        double bottom = screen.type().size().height() * 8 - 8;
        for (Rotation rotation : Rotation.values()) {
            Component component = placed(rotation);
            Point2D onMark = gridPoint(component, corner, bottom);
            assertThat(PixelScreenLayout.isOnOutsideMark(screen.type(), component,
                    screen.state(-1, -1, new OutOfRange(3, 200, 10)), onMark, FULL_SIZE)).as("%s", rotation).isTrue();
            assertThat(PixelScreenLayout.isOnOutsideMark(screen.type(), component, screen.state(), onMark, FULL_SIZE))
                    .isFalse();
            assertThat(PixelScreenLayout.isOnOutsideMark(screen.type(), component,
                    screen.state(-1, -1, new OutOfRange(3, 200, 10)), gridPoint(component, 20, 20), FULL_SIZE))
                    .isFalse();
        }
    }
}
