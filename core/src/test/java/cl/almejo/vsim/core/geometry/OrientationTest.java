package cl.almejo.vsim.core.geometry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;

class OrientationTest {

    private static final GridSize SIZE = new GridSize(4, 8);
    /** Asymmetric points of a 4 x 8 box: corners, edge middles and one inside point. */
    private static final List<GridPoint> POINTS = List.of(new GridPoint(0, 3), new GridPoint(0, 5),
            new GridPoint(2, 0), new GridPoint(4, 4), new GridPoint(2, 8), new GridPoint(1, 2), new GridPoint(0, 0),
            new GridPoint(4, 8));
    private static final GridPoint ORIGIN = new GridPoint(10, 20);
    private static final int AXIS_TWICE = 30;

    static List<Orientation> orientations() {
        return Orientation.all();
    }

    @Test
    void thereAreEightDistinctOrientationsUprightFirst() {
        assertThat(Orientation.all()).hasSize(8).doesNotHaveDuplicates();
        assertThat(Orientation.all().getFirst()).isEqualTo(Orientation.UPRIGHT);
        assertThat(Orientation.UPRIGHT).isEqualTo(new Orientation(Rotation.R0, false));
        assertThat(Orientation.of(Rotation.R90)).isEqualTo(new Orientation(Rotation.R90, false));
    }

    @Test
    void theEightOrientationsPlaceThePointsDifferently() {
        Set<List<GridPoint>> placements = new HashSet<>();
        for (Orientation orientation : Orientation.all()) {
            placements.add(POINTS.stream().map(point -> orientation.apply(point, SIZE)).toList());
        }
        assertThat(placements).hasSize(8);
    }

    @Test
    void unmirroredIsTheRotationAlone() {
        for (Rotation rotation : Rotation.values()) {
            for (GridPoint point : POINTS) {
                assertThat(Orientation.of(rotation).apply(point, SIZE)).isEqualTo(rotation.apply(point));
            }
        }
    }

    @Test
    void mirroredFlipsInsideTheBoxThenRotates() {
        GridPoint local = new GridPoint(1, 2);
        assertThat(new Orientation(Rotation.R0, true).apply(local, SIZE)).isEqualTo(new GridPoint(3, 2));
        assertThat(new Orientation(Rotation.R90, true).apply(local, SIZE)).isEqualTo(new GridPoint(-2, 3));
        assertThat(new Orientation(Rotation.R180, true).apply(local, SIZE)).isEqualTo(new GridPoint(-3, -2));
        assertThat(new Orientation(Rotation.R270, true).apply(local, SIZE)).isEqualTo(new GridPoint(2, -3));
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void toLocalUndoesApply(Orientation orientation) {
        for (GridPoint point : POINTS) {
            assertThat(orientation.toLocal(orientation.apply(point, SIZE), SIZE)).as("%s", point).isEqualTo(point);
        }
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void theBoxIsTheSameMirroredOrNot(Orientation orientation) {
        Orientation unmirrored = Orientation.of(orientation.rotation());
        assertThat(orientation.bounds(ORIGIN, SIZE)).isEqualTo(unmirrored.bounds(ORIGIN, SIZE))
                .isEqualTo(Bounds.rotated(ORIGIN, SIZE, orientation.rotation()));
        Bounds box = orientation.bounds(ORIGIN, SIZE);
        for (GridPoint point : POINTS) {
            assertThat(box.contains(ORIGIN.plus(orientation.apply(point, SIZE)))).isTrue();
        }
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void theOriginInABoxGivesThatBoxBack(Orientation orientation) {
        Bounds box = orientation.bounds(ORIGIN, SIZE);
        assertThat(orientation.originIn(box)).isEqualTo(ORIGIN);
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void aScreenMirrorLeftToRightIsTheReflectionOfEveryPoint(Orientation orientation) {
        assertReflects(orientation, orientation.screenMirrorHorizontal(),
                point -> new GridPoint(AXIS_TWICE - point.x(), point.y()));
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void aScreenMirrorTopToBottomIsTheReflectionOfEveryPoint(Orientation orientation) {
        assertReflects(orientation, orientation.screenMirrorVertical(),
                point -> new GridPoint(point.x(), AXIS_TWICE - point.y()));
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void screenMirrorsFlipTheFlagAndUndoThemselves(Orientation orientation) {
        assertThat(orientation.screenMirrorHorizontal().mirrored()).isNotEqualTo(orientation.mirrored());
        assertThat(orientation.screenMirrorVertical().mirrored()).isNotEqualTo(orientation.mirrored());
        assertThat(orientation.screenMirrorHorizontal().screenMirrorHorizontal()).isEqualTo(orientation);
        assertThat(orientation.screenMirrorVertical().screenMirrorVertical()).isEqualTo(orientation);
        assertThat(orientation.screenMirrorHorizontal().screenMirrorVertical())
                .isEqualTo(new Orientation(orientation.rotation().clockwise().clockwise(), orientation.mirrored()));
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void screenTurnsKeepTheMirror(Orientation orientation) {
        assertThat(orientation.clockwise())
                .isEqualTo(new Orientation(orientation.rotation().clockwise(), orientation.mirrored()));
        assertThat(orientation.counterClockwise())
                .isEqualTo(new Orientation(orientation.rotation().counterClockwise(), orientation.mirrored()));
        for (GridPoint point : POINTS) {
            assertThat(orientation.clockwise().apply(point, SIZE))
                    .isEqualTo(Rotation.R90.apply(orientation.apply(point, SIZE)));
        }
    }

    @ParameterizedTest
    @MethodSource("orientations")
    void mirroringThenTurningEqualsTurningTheOtherWayThenMirroring(Orientation orientation) {
        assertThat(orientation.screenMirrorHorizontal().clockwise())
                .isEqualTo(orientation.counterClockwise().screenMirrorHorizontal());
    }

    /**
     * Every point of a part placed with {@code before} at {@link #ORIGIN}, reflected by {@code reflection}, is where
     * the same local point lands with {@code after} at the origin that puts it in the reflected box.
     */
    private static void assertReflects(Orientation before, Orientation after, UnaryOperator<GridPoint> reflection) {
        Bounds box = before.bounds(ORIGIN, SIZE);
        Bounds reflectedBox = Bounds.of(reflection.apply(new GridPoint(box.x(), box.y())),
                reflection.apply(new GridPoint(box.maximumX(), box.maximumY())));
        GridPoint newOrigin = after.originIn(reflectedBox);
        assertThat(after.bounds(newOrigin, SIZE)).isEqualTo(reflectedBox);
        for (GridPoint point : POINTS) {
            GridPoint placed = ORIGIN.plus(before.apply(point, SIZE));
            assertThat(newOrigin.plus(after.apply(point, SIZE))).isEqualTo(reflection.apply(placed));
        }
    }
}
