package cl.almejo.vsim.ui.whatsnew;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

class BigPictureWindowTest {

    @Test
    void thePictureCanBeNamedForScreenReaders() {
        BigPictureWindow.Picture picture = new BigPictureWindow.Picture(
                new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB));

        assertThat(picture.getAccessibleContext()).as("the hand test of 2026-11-30: a null context, no window")
                .isNotNull();
    }
}
