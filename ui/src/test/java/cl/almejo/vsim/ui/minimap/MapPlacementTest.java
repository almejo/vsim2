package cl.almejo.vsim.ui.minimap;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MapPlacementTest {

    @Test
    void theSizeButtonCyclesSmallMediumLargeAndBack() {
        assertThat(MapSize.SMALL.next()).isEqualTo(MapSize.MEDIUM);
        assertThat(MapSize.MEDIUM.next()).isEqualTo(MapSize.LARGE);
        assertThat(MapSize.LARGE.next()).isEqualTo(MapSize.SMALL);
    }

    @Test
    void movingToACornerKeepsTheSizeAndTheCollapsedStateAndUsesTheUsualGap() {
        MapPlacement placement = new MapPlacement(MapCorner.BOTTOM_RIGHT, 80, 30, MapSize.LARGE, true);

        assertThat(placement.inCorner(MapCorner.TOP_LEFT)).isEqualTo(new MapPlacement(MapCorner.TOP_LEFT,
                MapPlacement.CORNER_GAP, MapPlacement.CORNER_GAP, MapSize.LARGE, true));
    }

    @Test
    void aNewSizeOrStateIsTheSamePlaceButAnotherCornerOrOffsetIsNot() {
        MapPlacement placement = new MapPlacement(MapCorner.BOTTOM_RIGHT, 80, 30, MapSize.LARGE, false);

        assertThat(placement.withSize(MapSize.SMALL).withCollapsed(true).samePlaceAs(placement)).isTrue();
        assertThat(placement.inCorner(MapCorner.BOTTOM_RIGHT).samePlaceAs(placement)).isFalse();
        assertThat(placement.inCorner(MapCorner.TOP_LEFT).inCorner(MapCorner.BOTTOM_RIGHT)
                .samePlaceAs(placement.inCorner(MapCorner.BOTTOM_RIGHT))).isTrue();
        assertThat(new MapPlacement(MapCorner.TOP_RIGHT, 80, 30, MapSize.LARGE, false).samePlaceAs(placement))
                .isFalse();
    }

    @Test
    void anOffsetIsNeverNegative() {
        assertThatThrownBy(() -> new MapPlacement(MapCorner.TOP_LEFT, -1, 0, MapSize.SMALL, false))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
