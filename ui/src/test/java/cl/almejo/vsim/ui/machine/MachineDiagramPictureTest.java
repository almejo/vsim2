package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.export.ContentPicture;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The picture of a machine's diagram that the exports, the PDF and the printer paint: states, arrows, bounds. */
class MachineDiagramPictureTest {

    private static BufferedImage paint(ContentPicture picture, boolean monochrome) {
        Bounds bounds = picture.gridBounds();
        BufferedImage image = new BufferedImage(bounds.width() * GridPoint.PIXELS_PER_UNIT,
                bounds.height() * GridPoint.PIXELS_PER_UNIT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        graphics.translate(-bounds.x() * GridPoint.PIXELS_PER_UNIT, -bounds.y() * GridPoint.PIXELS_PER_UNIT);
        picture.paint(graphics, ColorScheme.LIGHT, monochrome);
        graphics.dispose();
        return image;
    }

    @Test
    void theBoundsHoldEveryStateAndTheStatesArePainted() {
        ContentPicture picture = MachineDiagramPicture.of(MachineFixtures.detector()).orElseThrow();
        Bounds bounds = picture.gridBounds();

        // states at 0, 160 and 320 with a radius of 40: from -40 to 360 pixels
        assertThat(bounds.x() * GridPoint.PIXELS_PER_UNIT).isLessThanOrEqualTo(-40);
        assertThat((bounds.x() + bounds.width()) * GridPoint.PIXELS_PER_UNIT).isGreaterThanOrEqualTo(360);
        BufferedImage image = paint(picture, false);
        int ringX = 160 + 40 - bounds.x() * GridPoint.PIXELS_PER_UNIT;
        int ringY = 0 - bounds.y() * GridPoint.PIXELS_PER_UNIT;
        boolean ringPainted = false;
        for (int offset = -2; offset <= 2; offset++) {
            ringPainted |= image.getRGB(ringX + offset, ringY) != Color.WHITE.getRGB();
        }
        assertThat(ringPainted).as("the ring of the second state").isTrue();
    }

    @Test
    void blackAndWhiteHasOnlyGreys() {
        BufferedImage image = paint(MachineDiagramPicture.of(MachineFixtures.detector()).orElseThrow(), true);

        for (int pixelY = 0; pixelY < image.getHeight(); pixelY++) {
            for (int pixelX = 0; pixelX < image.getWidth(); pixelX++) {
                Color color = new Color(image.getRGB(pixelX, pixelY));
                assertThat(color.getRed()).as("grey at " + pixelX + "," + pixelY).isEqualTo(color.getGreen())
                        .isEqualTo(color.getBlue());
            }
        }
    }

    @Test
    void aMachineWithNothingDrawnHasNoPicture() {
        StateMachine empty = new StateMachine(List.of(), List.of(), Optional.empty(), List.of("x"), List.of("Z"),
                false, false, StateMachine.EDGE_FALLING, List.of());

        assertThat(MachineDiagramPicture.of(empty)).isEmpty();
    }
}
