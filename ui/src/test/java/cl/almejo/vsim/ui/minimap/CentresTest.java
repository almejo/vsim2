package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;

import static org.assertj.core.api.Assertions.assertThat;

class CentresTest {

    @Test
    void theCentreIsHalfWayAcrossTheBox() {
        assertThat(Centres.of(new Bounds(10, -4, 5, 2))).isEqualTo(new Point2D.Double(12.5, -3));
    }

    @Test
    void aBoxWithNoSizeIsItsOwnCentre() {
        assertThat(Centres.of(new Bounds(3, 4, 0, 0))).isEqualTo(new Point2D.Double(3, 4));
    }
}
