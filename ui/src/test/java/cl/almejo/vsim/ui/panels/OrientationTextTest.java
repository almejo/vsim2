package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrientationTextTest {

    @Test
    void anUprightPartSaysNothing() {
        assertThat(OrientationText.of(Orientation.UPRIGHT)).isEmpty();
    }

    @Test
    void saysTheTurnTheMirrorOrBoth() {
        assertThat(OrientationText.of(Orientation.of(Rotation.R90))).contains("Girada 90°");
        assertThat(OrientationText.of(Orientation.of(Rotation.R270))).contains("Girada 270°");
        assertThat(OrientationText.of(new Orientation(Rotation.R0, true))).contains("Espejada");
        assertThat(OrientationText.of(new Orientation(Rotation.R90, true))).contains("Girada 90°, espejada");
    }
}
