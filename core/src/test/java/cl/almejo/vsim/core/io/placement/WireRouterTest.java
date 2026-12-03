package cl.almejo.vsim.core.io.placement;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The router's bounds: a search heads for its goal instead of flooding the box around it, never looks past the
 * longest wire worth having, and gives up within its budget, so a big drawing cannot make one wire take minutes.
 */
class WireRouterTest {

    private static final int NET = 1;
    private static final int WALL = 2;
    private static final int UNLIMITED = Integer.MAX_VALUE;

    private final GridOccupancy occupancy = new GridOccupancy();
    private final WireRouter router = new WireRouter(occupancy);

    /**
     * Every L-shaped way across an empty box costs the same; a search that tried them all looked at the whole box
     * (300 × 200 units, a quarter of a million places, for one wire of a 32-bit design in gates).
     */
    @Test
    void aLongWireAcrossAnEmptyBoxLooksAtFewPlaces() {
        GridPoint start = new GridPoint(0, 0);
        GridPoint goal = new GridPoint(300, 200);
        occupancy.addPoint(start, NET);
        occupancy.addPoint(goal, NET);

        Optional<List<GridPoint>> wire = router.route(start, NET, goal::equals, Bounds.of(start, goal),
                distanceTo(goal), router.gridRules(), new WireRouter.Limits(UNLIMITED, 5_000));

        assertThat(wire).hasValueSatisfying(corners -> assertThat(corners).hasSize(3)
                .startsWith(start).endsWith(goal));
        assertThat(router.statesSearched()).isLessThan(5_000);
    }

    @Test
    void aWayLongerThanTheLongestWireIsNotTaken() {
        GridPoint start = new GridPoint(0, 0);
        GridPoint goal = new GridPoint(10, 0);
        for (int y = -5; y <= 5; y++) {
            occupancy.addPoint(new GridPoint(5, y), WALL);
        }
        Bounds area = new Bounds(-2, -10, 14, 20);

        // Around the wall: 6 up (or down), 10 across, 6 back.
        assertThat(router.route(start, NET, goal::equals, area, distanceTo(goal), router.gridRules(),
                new WireRouter.Limits(21, UNLIMITED))).isEmpty();
        assertThat(router.route(start, NET, goal::equals, area, distanceTo(goal), router.gridRules(),
                new WireRouter.Limits(22, UNLIMITED))).hasValueSatisfying(corners -> assertThat(corners)
                .hasSize(4).startsWith(start).endsWith(goal));
    }

    @Test
    void aPinWalledInGivesUpWithinItsBudget() {
        GridPoint start = new GridPoint(0, 0);
        GridPoint goal = new GridPoint(100, 0);
        for (int step = -40; step <= 40; step++) {
            occupancy.addPoint(new GridPoint(step, -40), WALL);
            occupancy.addPoint(new GridPoint(step, 40), WALL);
            occupancy.addPoint(new GridPoint(-40, step), WALL);
            occupancy.addPoint(new GridPoint(40, step), WALL);
        }

        Optional<List<GridPoint>> wire = router.route(start, NET, goal::equals, new Bounds(-50, -50, 160, 100),
                distanceTo(goal), router.gridRules(), new WireRouter.Limits(UNLIMITED, 1_000));

        assertThat(wire).isEmpty();
        assertThat(router.statesSearched()).isLessThanOrEqualTo(1_000 + 4);
    }

    private static ToIntFunction<GridPoint> distanceTo(GridPoint goal) {
        return point -> Math.abs(point.x() - goal.x()) + Math.abs(point.y() - goal.y());
    }
}
