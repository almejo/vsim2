package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class OffViewTest {

    private static final Rectangle2D VIEW = new Rectangle2D.Double(0, 0, 100, 100);

    private record FakeContent(List<MapItem> items) implements MapContent {
        @Override
        public long revision() {
            return 1;
        }

        @Override
        public List<MapLine> lines() {
            return List.of();
        }

        @Override
        public Optional<Bounds> extent() {
            return Optional.empty();
        }
    }

    private static MapItem part(int x, int y) {
        return new MapItem(MapItem.Kind.PART, new Bounds(x, y, 10, 10), "");
    }

    private static List<OffViewGroup> of(MapItem... items) {
        return OffView.of(VIEW, new FakeContent(List.of(items)), List.of());
    }

    private static OffViewGroup group(List<OffViewGroup> groups, Direction direction) {
        return groups.stream().filter(candidate -> candidate.direction() == direction).findFirst().orElseThrow();
    }

    @Test
    void eachOfTheEightDirectionsIsReported() {
        assertThat(of(part(40, -50)).getFirst().direction()).isEqualTo(Direction.NORTH);
        assertThat(of(part(150, -50)).getFirst().direction()).isEqualTo(Direction.NORTH_EAST);
        assertThat(of(part(150, 40)).getFirst().direction()).isEqualTo(Direction.EAST);
        assertThat(of(part(150, 150)).getFirst().direction()).isEqualTo(Direction.SOUTH_EAST);
        assertThat(of(part(40, 150)).getFirst().direction()).isEqualTo(Direction.SOUTH);
        assertThat(of(part(-50, 150)).getFirst().direction()).isEqualTo(Direction.SOUTH_WEST);
        assertThat(of(part(-50, 40)).getFirst().direction()).isEqualTo(Direction.WEST);
        assertThat(of(part(-50, -50)).getFirst().direction()).isEqualTo(Direction.NORTH_WEST);
    }

    @Test
    void aPartStraddlingOrTouchingTheEdgeCountsAsVisible() {
        assertThat(of(part(95, 40), part(-5, 40), part(40, 95), part(40, -10), part(40, 40))).isEmpty();
        assertThat(of(part(100, 40), part(-10, 40))).isEmpty();
    }

    @Test
    void groupsCountTheirPartsAndSpanAlongTheEdge() {
        List<OffViewGroup> groups = of(part(150, 20), part(300, 60), part(10, 500));

        assertThat(groups).hasSize(2);
        OffViewGroup east = group(groups, Direction.EAST);
        assertThat(east.count()).isEqualTo(2);
        assertThat(east.spanStart()).isEqualTo(20);
        assertThat(east.spanEnd()).isEqualTo(70);
        OffViewGroup south = group(groups, Direction.SOUTH);
        assertThat(south.spanStart()).isEqualTo(10);
        assertThat(south.spanEnd()).isEqualTo(20);
    }

    @Test
    void theNearestPartIsTheClosestToTheViewCentre() {
        MapItem far = part(900, 40);
        MapItem near = part(200, 40);

        assertThat(of(far, near).getFirst().nearest()).isEqualTo(near.bounds());
    }

    @Test
    void onlyPartsCountNotFramesOrNotes() {
        MapItem frame = new MapItem(MapItem.Kind.FRAME, new Bounds(200, 0, 50, 50), "f");
        MapItem note = new MapItem(MapItem.Kind.NOTE, new Bounds(0, 300, 5, 5), "");

        assertThat(of(frame, note)).isEmpty();
    }

    @Test
    void aProblemOnlyMarksTheGroupsItLiesTowards() {
        MapProblem eastProblem = new MapProblem(new Bounds(500, 40, 2, 2), "x");
        MapProblem insideProblem = new MapProblem(new Bounds(50, 50, 2, 2), "y");

        List<OffViewGroup> groups = OffView.of(VIEW, new FakeContent(List.of(part(150, 40), part(40, 150))),
                List.of(eastProblem, insideProblem));

        assertThat(group(groups, Direction.EAST).hasProblem()).isTrue();
        assertThat(group(groups, Direction.SOUTH).hasProblem()).isFalse();
    }

    @Test
    void theGroupCountsTheProblemsThatLieItsWay() {
        List<MapProblem> problems = List.of(new MapProblem(new Bounds(500, 40, 2, 2), "x"),
                new MapProblem(new Bounds(300, 60, 2, 2), "y"), new MapProblem(new Bounds(40, 400, 2, 2), "z"));

        List<OffViewGroup> groups = OffView.of(VIEW, new FakeContent(List.of(part(150, 40), part(40, 150))),
                problems);

        assertThat(group(groups, Direction.EAST).problemCount()).isEqualTo(2);
        assertThat(group(groups, Direction.SOUTH).problemCount()).isEqualTo(1);
    }

    @Test
    void nothingIsOffViewWhenThereAreNoParts() {
        assertThat(of()).isEmpty();
    }
}
