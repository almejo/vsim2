package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.pixels.OutOfRange;
import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** What of a pixel screen has to be painted again from one state to another. */
class PixelScreenChangeTest {

    private static final int PIXEL = 2;
    private static final int LEFT = 40 * GridPoint.PIXELS_PER_UNIT;
    private static final int TOP = 50 * GridPoint.PIXELS_PER_UNIT;

    private final PixelScreens screen = PixelScreens.of(64, 32, 1, 4, PixelScreenTypes.INPUT,
            PixelScreenTypes.COORDINATES, PixelScreenTypes.SHOW_CURSOR, true);

    private Optional<Rectangle2D> change(PixelScreenState before, PixelScreenState after) {
        Component component = screen.type().newComponent(new ElementId("p1"), new GridPoint(40, 50), Rotation.R0,
                screen.parameters(), "");
        return PixelScreenChange.between(before, after, screen.type(), component, 1);
    }

    @Test
    void onlyTheRowsWritten() {
        PixelScreenState before = screen.state();
        PixelScreenState after = screen.write(5, 10, 1).write(60, 12, 1).state();

        Rectangle2D changed = change(before, after).orElseThrow();

        assertThat(changed.getHeight()).isEqualTo(3 * PIXEL);
        assertThat(changed.getWidth()).isEqualTo(64 * PIXEL);
        assertThat(changed.getY() - TOP).isEqualTo(8 + 10 * PIXEL);
    }

    @Test
    void nothingWhenItLooksTheSame() {
        assertThat(change(screen.state(), screen.state())).isEmpty();
    }

    @Test
    void theCursorWhereItWasAndWhereItIs() {
        Rectangle2D changed = change(screen.state(3, 4, OutOfRange.NONE), screen.state(20, 25, OutOfRange.NONE))
                .orElseThrow();

        assertThat(changed.intersects(LEFT + 8 + 3 * PIXEL, TOP + 8 + 4 * PIXEL, PIXEL, PIXEL)).isTrue();
        assertThat(changed.intersects(LEFT + 8 + 20 * PIXEL, TOP + 8 + 25 * PIXEL, PIXEL, PIXEL)).isTrue();
        assertThat(changed.getWidth()).isLessThan(30 * PIXEL);
    }

    @Test
    void theMarkWhenAPointFallsOutside() {
        Rectangle2D changed = change(screen.state(), screen.state(0, 0, new OutOfRange(3, 200, 10))).orElseThrow();

        assertThat(changed.getY()).isGreaterThan(TOP + 8 + 30 * PIXEL);
    }
}
