package cl.almejo.vsim.ui.minimap;

import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

import static org.assertj.core.api.Assertions.assertThat;

class MapPlaceTest {

    private static final Dimension WIDE_PANE = new Dimension(1280, 800);
    private static final double NO_INTERFACE_SCALE = 1.0;

    private static MapPlace placeOf(MapPlacement placement) {
        return new MapPlace(placement, NO_INTERFACE_SCALE);
    }

    @Test
    void aDraggedMapFollowsThePointerButStaysInsideThePane() {
        Rectangle start = new Rectangle(300, 200, 80, 60);
        Dimension pane = new Dimension(400, 300);

        assertThat(MapPlace.draggedTopLeft(start, -30, 10, pane)).isEqualTo(new Point(270, 210));
        assertThat(MapPlace.draggedTopLeft(start, -400, 50, pane)).isEqualTo(new Point(0, 240));
        assertThat(MapPlace.draggedTopLeft(start, 90, -500, pane)).isEqualTo(new Point(320, 0));
    }

    @Test
    void theDefaultMapSitsInTheBottomRightCornerAtTheGapWithItsBarAboveThePicture() {
        Rectangle bounds = placeOf(MapPlacement.DEFAULT).bounds(WIDE_PANE, MapSize.MEDIUM, false);

        int expectedHeight = MapSize.MEDIUM.height() + MapPlace.BAR_HEIGHT;
        assertThat(bounds).isEqualTo(new Rectangle(1280 - 12 - 220, 800 - 12 - expectedHeight, 220, expectedHeight));
    }

    @Test
    void thePictureAreaIsTheMapWithoutItsBar() {
        MapPlace place = placeOf(MapPlacement.DEFAULT);
        Rectangle bounds = place.bounds(WIDE_PANE, MapSize.MEDIUM, false);

        Rectangle picture = place.pictureArea(bounds);

        assertThat(picture).isEqualTo(new Rectangle(bounds.x, bounds.y + MapPlace.BAR_HEIGHT,
                bounds.width, bounds.height - MapPlace.BAR_HEIGHT));
    }

    @Test
    void eachSizeIsCappedByItsShareOfThePane() {
        Dimension narrowPane = new Dimension(600, 400);

        Rectangle large = placeOf(MapPlacement.DEFAULT).bounds(narrowPane, MapSize.LARGE, false);

        assertThat(large.width).isEqualTo(300);
        assertThat(large.height).isEqualTo(200 + MapPlace.BAR_HEIGHT);
    }

    @Test
    void theCollapsedButtonIsASmallSquareInTheSameCorner() {
        Rectangle button = placeOf(MapPlacement.DEFAULT).bounds(WIDE_PANE, MapSize.MEDIUM, true);

        assertThat(button).isEqualTo(new Rectangle(1280 - 12 - MapPlace.BUTTON_SIZE, 800 - 12 - MapPlace.BUTTON_SIZE,
                MapPlace.BUTTON_SIZE, MapPlace.BUTTON_SIZE));
    }

    @Test
    void sizesFollowTheInterfaceSize() {
        MapPlace doubled = new MapPlace(MapPlacement.DEFAULT, 2.0);

        Rectangle bounds = doubled.bounds(new Dimension(4000, 3000), MapSize.SMALL, false);

        assertThat(bounds.width).isEqualTo(300);
        assertThat(bounds.height).isEqualTo(180 + 2 * MapPlace.BAR_HEIGHT);
    }

    @Test
    void aDropNearACornerSnapsIntoItAtTheGap() {
        MapPlace place = placeOf(MapPlacement.DEFAULT);
        Rectangle bounds = place.bounds(WIDE_PANE, MapSize.MEDIUM, false);

        MapPlacement dropped = place.dropAt(new Point(50, 800 - bounds.height - 70), WIDE_PANE);

        assertThat(dropped).isEqualTo(MapPlacement.DEFAULT.inCorner(MapCorner.BOTTOM_LEFT));
    }

    @Test
    void aDropFarFromEveryCornerStaysWhereItIsAnchoredToTheNearestCorner() {
        MapPlace place = placeOf(MapPlacement.DEFAULT);
        Rectangle bounds = place.bounds(WIDE_PANE, MapSize.MEDIUM, false);

        MapPlacement dropped = place.dropAt(new Point(900, 300), WIDE_PANE);

        assertThat(dropped.corner()).isEqualTo(MapCorner.TOP_RIGHT);
        assertThat(dropped.offsetX()).isEqualTo(1280 - 900 - bounds.width);
        assertThat(dropped.offsetY()).isEqualTo(300);
        assertThat(placeOf(dropped).bounds(WIDE_PANE, MapSize.MEDIUM, false).getLocation())
                .isEqualTo(new Point(900, 300));
    }

    @Test
    void aDropWithOnlyOneSideNearTheCornerDoesNotSnap() {
        MapPlace place = placeOf(MapPlacement.DEFAULT);

        MapPlacement dropped = place.dropAt(new Point(20, 250), WIDE_PANE);

        assertThat(dropped.corner()).isEqualTo(MapCorner.TOP_LEFT);
        assertThat(dropped.offsetX()).isEqualTo(20);
        assertThat(dropped.offsetY()).isEqualTo(250);
    }

    @Test
    void aDropKeepsTheSizeAndTheCollapsedState() {
        MapPlacement collapsedLarge = MapPlacement.DEFAULT.withSize(MapSize.LARGE).withCollapsed(true);

        MapPlacement dropped = placeOf(collapsedLarge).dropAt(new Point(600, 100), WIDE_PANE);

        assertThat(dropped.size()).isEqualTo(MapSize.LARGE);
        assertThat(dropped.collapsed()).isTrue();
    }

    @Test
    void aDropOutsideThePaneIsPulledBackInsideBeforeAnchoring() {
        MapPlacement dropped = placeOf(MapPlacement.DEFAULT).dropAt(new Point(-300, -40), WIDE_PANE);

        assertThat(dropped).isEqualTo(MapPlacement.DEFAULT.inCorner(MapCorner.TOP_LEFT));
    }

    @Test
    void theOffsetFromTheAnchorCornerIsKeptWhenThePaneResizes() {
        MapPlace place = placeOf(MapPlacement.DEFAULT);
        MapPlacement dropped = place.dropAt(new Point(900, 450), WIDE_PANE);
        Rectangle before = placeOf(dropped).bounds(WIDE_PANE, MapSize.MEDIUM, false);

        Dimension biggerPane = new Dimension(1600, 1000);
        Rectangle after = placeOf(dropped).bounds(biggerPane, MapSize.MEDIUM, false);

        assertThat(dropped.corner()).isEqualTo(MapCorner.BOTTOM_RIGHT);
        assertThat(biggerPane.width - after.x - after.width).isEqualTo(WIDE_PANE.width - before.x - before.width);
        assertThat(biggerPane.height - after.y - after.height).isEqualTo(WIDE_PANE.height - before.y - before.height);
    }

    @Test
    void aFarOffsetIsClampedIntoASmallerPane() {
        MapPlacement farFromTheCorner = new MapPlacement(MapCorner.BOTTOM_RIGHT, 2000, 1500, MapSize.MEDIUM, false);

        Rectangle bounds = placeOf(farFromTheCorner).bounds(WIDE_PANE, MapSize.MEDIUM, false);

        assertThat(bounds.x).isZero();
        assertThat(bounds.y).isZero();
    }

    @Test
    void aTinyPaneGetsAMapNoBiggerThanItself() {
        Dimension tinyPane = new Dimension(80, 50);

        Rectangle bounds = placeOf(MapPlacement.DEFAULT).bounds(tinyPane, MapSize.LARGE, false);

        assertThat(new Rectangle(tinyPane).contains(bounds)).isTrue();
        assertThat(bounds.width).isEqualTo(80);
        assertThat(bounds.height).isEqualTo(50);
    }

    @Test
    void anEmptyPaneGetsAnEmptyRectangle() {
        Rectangle bounds = placeOf(MapPlacement.DEFAULT).bounds(new Dimension(0, 0), MapSize.MEDIUM, false);

        assertThat(bounds.isEmpty()).isTrue();
        assertThat(bounds.getLocation()).isEqualTo(new Point(0, 0));
    }

    @Test
    void theMapMovesToTheOtherBottomCornerWhileThePresentPanelCoversItsCorner() {
        Rectangle presentPanel = new Rectangle(900, 500, 380, 300);

        Rectangle bounds = placeOf(MapPlacement.DEFAULT).avoiding(presentPanel)
                .bounds(WIDE_PANE, MapSize.MEDIUM, false);

        assertThat(bounds.x).isEqualTo(12);
        assertThat(bounds.y + bounds.height).isEqualTo(800 - 12);
        assertThat(bounds.intersects(presentPanel)).isFalse();
    }

    @Test
    void thePresentPanelElsewhereLeavesTheMapInItsPlace() {
        Rectangle presentPanel = new Rectangle(0, 0, 300, 200);
        MapPlace place = placeOf(MapPlacement.DEFAULT);

        Rectangle avoiding = place.avoiding(presentPanel).bounds(WIDE_PANE, MapSize.MEDIUM, false);

        assertThat(avoiding).isEqualTo(place.bounds(WIDE_PANE, MapSize.MEDIUM, false));
    }

    @Test
    void avoidingThePresentPanelIsNotSavedInThePlacement() {
        MapPlace place = placeOf(MapPlacement.DEFAULT).avoiding(new Rectangle(900, 500, 380, 300));

        assertThat(place.placement()).isEqualTo(MapPlacement.DEFAULT);
    }
}
