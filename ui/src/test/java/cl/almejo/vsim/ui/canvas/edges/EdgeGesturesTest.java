package cl.almejo.vsim.ui.canvas.edges;

import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import org.junit.jupiter.api.Test;

import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class EdgeGesturesTest {

    private static final Rectangle TARGET = new Rectangle(10, 10, 20, 20);
    private final AtomicInteger clicks = new AtomicInteger();

    private static CanvasMouseEvent at(double screenX, double screenY) {
        return new CanvasMouseEvent(new Point2D.Double(0, 0), new GridPoint(0, 0),
                new Point2D.Double(screenX, screenY), CanvasMouseEvent.PRIMARY, false, false, 1);
    }

    @Test
    void releasingOverTheSameTargetActs() {
        EdgeGesture gesture = EdgeGestures.click(TARGET::contains, clicks::incrementAndGet);

        gesture.drag(at(100, 100));
        gesture.release(at(15, 15));

        assertThat(clicks).hasValue(1);
    }

    @Test
    void releasingElsewhereDoesNothing() {
        EdgeGesture gesture = EdgeGestures.click(TARGET::contains, clicks::incrementAndGet);

        gesture.release(at(100, 100));

        assertThat(clicks).hasValue(0);
    }

    @Test
    void cancellingDoesNothing() {
        EdgeGesture gesture = EdgeGestures.click(TARGET::contains, clicks::incrementAndGet);

        gesture.cancel();

        assertThat(clicks).hasValue(0);
    }

    @Test
    void theNoGestureIgnoresEverything() {
        EdgeGestures.NONE.drag(at(15, 15));
        EdgeGestures.NONE.release(at(15, 15));
        EdgeGestures.NONE.cancel();

        assertThat(clicks).hasValue(0);
    }
}
