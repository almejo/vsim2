package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.LoopSide;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

/** Self loops of a state placed on the same side fan out around that side instead of lying on one another. */
class MachineLoopFanTest {

    private static final DiagramPoint CENTRE = new DiagramPoint(200, 200);

    private static StateMachine withLoops(LoopSide... sides) {
        MachineState state = new MachineState("a", "A", CENTRE, List.of());
        List<MachineTransition> loops = new ArrayList<>();
        for (int index = 0; index < sides.length; index++) {
            loops.add(new MachineTransition("t" + index, "a", "a", "", List.of(), Optional.of(sides[index])));
        }
        return new StateMachine(List.of(state), loops, Optional.of("a"), List.of(), List.of(), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    private static double angleOf(Point2D point) {
        return Math.atan2(point.getY() - CENTRE.y(), point.getX() - CENTRE.x());
    }

    @Test
    void twoLoopsOnTheTopFanOutSymmetricallyAroundIt() {
        StateMachine machine = withLoops(LoopSide.TOP, LoopSide.TOP);
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine);

        Point2D first = geometry.arrow("t0").labelAnchor();
        Point2D second = geometry.arrow("t1").labelAnchor();

        assertThat(first.distance(second)).as("no two labels on one place").isGreaterThan(20);
        assertThat(angleOf(first) + angleOf(second)).as("symmetric around straight up")
                .isCloseTo(-Math.PI, offset(1e-6));
    }

    @Test
    void aLoneLoopOnASideStaysStraightOnIt() {
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(withLoops(LoopSide.RIGHT));

        assertThat(angleOf(geometry.arrow("t0").labelAnchor())).isCloseTo(0, offset(1e-6));
    }

    @Test
    void loopsOnDifferentSidesDoNotMove() {
        MachineDiagramGeometry geometry = MachineDiagramGeometry.of(
                withLoops(LoopSide.TOP, LoopSide.LEFT, LoopSide.TOP));

        assertThat(angleOf(geometry.arrow("t1").labelAnchor())).isCloseTo(Math.PI, offset(1e-6));
        assertThat(geometry.arrow("t0").labelAnchor().distance(geometry.arrow("t2").labelAnchor()))
                .isGreaterThan(20);
    }
}
