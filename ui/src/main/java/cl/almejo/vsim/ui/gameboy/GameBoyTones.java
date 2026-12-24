package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.pixels.Palette;

import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * The four greens of the Game Boy's tones, the ones the pixel screen draws them in (0 the lightest), and the pictures
 * the viewers make from tone numbers.
 */
final class GameBoyTones {

    /** In a picture of tones, what is not drawn (a sprite's colour 0, what is outside the window). */
    static final int TRANSPARENT = -1;

    private static final Palette GREENS = Palette.greens(2);

    private GameBoyTones() {
    }

    /** The green of tone 0–3. */
    static Color color(int tone) {
        return new Color(GREENS.color(tone));
    }

    /** A picture of {@code tones} (row by row), {@link #TRANSPARENT} ones left clear. */
    static BufferedImage image(int[] tones, int width) {
        int height = tones.length / width;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int index = 0; index < tones.length; index++) {
            if (tones[index] != TRANSPARENT) {
                image.setRGB(index % width, index / width, GREENS.color(tones[index]) | 0xFF000000);
            }
        }
        return image;
    }
}
