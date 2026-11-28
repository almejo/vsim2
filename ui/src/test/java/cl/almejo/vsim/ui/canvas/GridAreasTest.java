package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;

import static org.assertj.core.api.Assertions.assertThat;

class GridAreasTest {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;

    @Test
    void anAreaRoundsOutwardToWholeGridUnits() {
        // 8 px per unit: 13 px wide starting at 0 covers 2 units
        assertThat(GridAreas.covering(new Rectangle2D.Double(0, 0, 13, 8), UNIT)).isEqualTo(new Bounds(0, 0, 2, 1));
        // starting inside a unit: floor the start, ceil the end (4..17 px is units 0..3)
        assertThat(GridAreas.covering(new Rectangle2D.Double(4, -4, 13, 8), UNIT)).isEqualTo(new Bounds(0, -1, 3, 2));
    }

    @Test
    void anAreaAlreadyInGridUnitsUsesAUnitOfOne() {
        assertThat(GridAreas.covering(new Rectangle2D.Double(1.5, 2, 2, 0.2), 1)).isEqualTo(new Bounds(1, 2, 3, 1));
    }

    @Test
    void theInverseGivesTheDiagramPixelsOfGridBounds() {
        assertThat(GridAreas.inPixels(new Bounds(2, -1, 3, 4), UNIT))
                .isEqualTo(new Rectangle2D.Double(2 * UNIT, -UNIT, 3 * UNIT, 4 * UNIT));
    }

    @Test
    void aPointRoundsToTheNearestGridUnit() {
        assertThat(GridAreas.nearestPoint(11.9, -3.9, UNIT)).isEqualTo(new GridPoint(1, 0));
    }
}
