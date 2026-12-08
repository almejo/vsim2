package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ColorSchemes;
import cl.almejo.vsim.ui.theme.ReadableColors;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

class TutorialRingTest {

    private static final int SIZE = 60;
    private static final double LEAST_CONTRAST = 3;

    @Test
    void theRingStandsOutAtThreeToOneOnTheCanvasOfEveryColourScheme() {
        for (String id : ColorSchemes.ids()) {
            ColorScheme scheme = ColorSchemes.byId(id).orElseThrow();
            Color background = scheme.background();
            BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
            Graphics2D painter = image.createGraphics();
            try {
                painter.setColor(background);
                painter.fillRect(0, 0, SIZE, SIZE);
                TutorialRing.paintRing(painter, new RoundRectangle2D.Float(15, 15, 30, 30, 12, 12), 3);
            } finally {
                painter.dispose();
            }

            double strongest = 0;
            for (int x = 0; x < SIZE / 2; x++) { // across the ring's left side, from the canvas inwards
                strongest = Math.max(strongest,
                        ReadableColors.contrast(new Color(image.getRGB(x, SIZE / 2)), background));
            }
            assertThat(strongest).as("scheme %s (the review of 2026-11-30: 1.38 on CLASSIC)", id)
                    .isGreaterThanOrEqualTo(LEAST_CONTRAST);
        }
    }
}
