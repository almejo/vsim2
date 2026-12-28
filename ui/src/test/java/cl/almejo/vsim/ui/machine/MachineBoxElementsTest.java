package cl.almejo.vsim.ui.machine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.function.Function;

class MachineBoxElementsTest {

    private static final Rectangle2D FIRST = new Rectangle2D.Double(0, 0, 10, 10);
    private static final Rectangle2D SECOND = new Rectangle2D.Double(5, 5, 10, 10);

    @Test
    void theLastPaintedWinsWhereTwoOverlap() {
        List<Rectangle2D> boxes = List.of(FIRST, SECOND);

        assertThat(MachineBoxElements.topmost(boxes, Function.identity(), new Point2D.Double(7, 7))).contains(SECOND);
        assertThat(MachineBoxElements.topmost(boxes, Function.identity(), new Point2D.Double(2, 2))).contains(FIRST);
    }

    @Test
    void thereIsNoneWhereNothingIs() {
        assertThat(MachineBoxElements.topmost(List.of(FIRST), Function.identity(), new Point2D.Double(50, 50)))
                .isEmpty();
        assertThat(MachineBoxElements.topmost(List.<Rectangle2D>of(), Function.identity(), new Point2D.Double(1, 1)))
                .isEmpty();
    }
}
