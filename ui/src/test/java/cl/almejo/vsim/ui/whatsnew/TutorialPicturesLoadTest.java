package cl.almejo.vsim.ui.whatsnew;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

/** How the tutorial gets its pictures: only the shown language and theme are kept, and they shrink without aliasing. */
class TutorialPicturesLoadTest {

    private static final int BOX_WIDTH = 560;
    private static final int BOX_HEIGHT = 343;

    @Test
    void onlyThePicturesOfTheShownLanguageAndThemeAreKept() {
        TutorialPictures pictures = new TutorialPictures();
        assertThat(pictures.load("es", TutorialPictures.Theme.LIGHT, 1)).isPresent();
        assertThat(pictures.load("es", TutorialPictures.Theme.LIGHT, 2)).isPresent();
        assertThat(pictures.keptPictures()).isEqualTo(2);

        assertThat(pictures.load("en", TutorialPictures.Theme.DARK, 1)).isPresent();

        assertThat(pictures.keptPictures()).isEqualTo(1);
        assertThat(new TutorialPictures().keptPictures()).as("each owner keeps its own").isZero();
    }

    /**
     * The panel shows the 1280 pixels wide pictures in a much smaller box: in one bicubic step the small text of VSim's
     * menus and its fine lines come out jagged; shrunk by halves first it stays close to an exact average of the
     * pixels it covers.
     */
    @Test
    void aPictureShrunkToTheBoxStaysCloseToTheAverageOfItsPixels() {
        BufferedImage text = new BufferedImage(TutorialPictures.WIDTH, TutorialPictures.HEIGHT,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = text.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, text.getWidth(), text.getHeight());
        graphics.setColor(Color.BLACK);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (int line = 0; line < 50; line++) {
            graphics.drawString("Archivo Editar Ver Simulación Lógica Ventana Ayuda 0123456789 abcdefghij", 5,
                    15 + line * 15);
        }
        for (int column = 0; column < text.getWidth(); column += 2) { // a band of one-pixel lines, as a grid
            graphics.drawLine(column, text.getHeight() - 24, column, text.getHeight());
        }
        graphics.dispose();

        BufferedImage shrunk = TutorialPictures.scaled(text, BOX_WIDTH, BOX_HEIGHT);

        assertThat(shrunk.getWidth()).isEqualTo(BOX_WIDTH);
        assertThat(shrunk.getHeight()).isEqualTo(BOX_HEIGHT);
        assertThat(meanDifference(shrunk, averaged(text))).isLessThan(11.0); // one bicubic step: about 15
    }

    private static BufferedImage averaged(BufferedImage source) {
        Image averaged = source.getScaledInstance(BOX_WIDTH, BOX_HEIGHT, Image.SCALE_AREA_AVERAGING);
        BufferedImage result = new BufferedImage(BOX_WIDTH, BOX_HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        graphics.drawImage(averaged, 0, 0, null);
        graphics.dispose();
        return result;
    }

    private static double meanDifference(BufferedImage first, BufferedImage second) {
        long total = 0;
        for (int row = 0; row < first.getHeight(); row++) {
            for (int column = 0; column < first.getWidth(); column++) {
                total += Math.abs((first.getRGB(column, row) & 0xFF) - (second.getRGB(column, row) & 0xFF));
            }
        }
        return total / (double) (first.getWidth() * first.getHeight());
    }
}
