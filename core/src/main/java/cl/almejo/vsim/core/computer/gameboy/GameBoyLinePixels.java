package cl.almejo.vsim.core.computer.gameboy;

import java.util.Arrays;

/**
 * The 160 tones (0–3, after the palettes) of the line being sent to the screen, computed at the start of mode 3 and
 * sent eight at a time. Immutable; equal by its tones.
 */
public final class GameBoyLinePixels {

    /** The screen's width. */
    public static final int WIDTH = 160;
    /** A line never drawn: every tone 0. */
    public static final GameBoyLinePixels BLANK = new GameBoyLinePixels(new byte[WIDTH]);

    private static final int BITS_PER_TONE = 2;

    private final byte[] tones;

    private GameBoyLinePixels(byte[] tones) {
        this.tones = tones;
    }

    /** The line of {@code tones}, 160 numbers 0–3 (copied). */
    static GameBoyLinePixels of(int[] tones) {
        if (tones.length != WIDTH) {
            throw new IllegalArgumentException("a line has 160 pixels, not " + tones.length);
        }
        byte[] copy = new byte[WIDTH];
        for (int column = 0; column < WIDTH; column++) {
            copy[column] = (byte) tones[column];
        }
        return new GameBoyLinePixels(copy);
    }

    public int tone(int column) {
        return tones[column];
    }

    /** {@code count} tones from {@code first} in one word, the first one in the top bits (as the screen reads D). */
    public int word(int first, int count) {
        int word = 0;
        for (int column = first; column < first + count; column++) {
            word = word << BITS_PER_TONE | tones[column];
        }
        return word;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof GameBoyLinePixels line && Arrays.equals(tones, line.tones);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(tones);
    }
}
