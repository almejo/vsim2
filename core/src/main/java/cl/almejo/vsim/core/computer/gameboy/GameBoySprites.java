package cl.almejo.vsim.core.computer.gameboy;

import java.util.Arrays;
import java.util.Comparator;
import java.util.function.IntUnaryOperator;

import static cl.almejo.vsim.core.computer.gameboy.GameBoyTiles.TILE_SIZE;

/**
 * The sprites of a line (Pan Docs «OAM», «Object priority»; adapted from OSOM's {@code GPU.collectVisibleSprites} and
 * {@code renderSingleSprite}): the first ten of the OAM whose rows cross the line, whatever their X; among them the
 * smaller X is in front, and on the same X the lower OAM number. Colour 0 is transparent. Attribute bits: 7 behind
 * background colours 1–3, 6 Y flip, 5 X flip, 4 palette OBP1 (else OBP0). 8 × 16 sprites ignore the tile's low bit.
 */
final class GameBoySprites {

    /** The sprites one line can show. */
    static final int PER_LINE = 10;
    /** The OAM holds this many sprites of four bytes: Y + 16, X + 8, tile, attributes. */
    static final int COUNT = 40;
    static final int BYTES_EACH = 4;
    static final int Y_OFFSET = 16;
    static final int X_OFFSET = 8;
    static final int BEHIND_BACKGROUND = 0x80;
    static final int Y_FLIP = 0x40;
    static final int X_FLIP = 0x20;
    static final int SECOND_PALETTE = 0x10;
    private static final int TALL = 2 * TILE_SIZE;
    private static final int EVEN_TILE = 0xFE;
    private static final int WIDTH = GameBoyLinePixels.WIDTH;
    private static final int TRANSPARENT = 0;

    /**
     * The line as it is being drawn: the background's colour numbers, the tones so far, and the columns a sprite in
     * front already took.
     */
    private record Layers(int[] colours, int[] tones, boolean[] taken) {
    }

    private GameBoySprites() {
    }

    /** The OAM numbers of the sprites on {@code line}, at most ten, in OAM order. */
    static int[] onLine(SharedBytes oam, int line, int height) {
        return onLine((IntUnaryOperator) oam::get, line, height);
    }

    /** The same, reading the OAM through {@code oamByte}. */
    static int[] onLine(IntUnaryOperator oamByte, int line, int height) {
        int[] found = new int[PER_LINE];
        int count = 0;
        for (int sprite = 0; sprite < COUNT && count < PER_LINE; sprite++) {
            int top = oamByte.applyAsInt(sprite * BYTES_EACH) - Y_OFFSET;
            if (line >= top && line < top + height) {
                found[count++] = sprite;
            }
        }
        return Arrays.copyOf(found, count);
    }

    /**
     * Puts the line's sprites over {@code tones}; {@code colours} are the background's colour numbers (before the
     * palette), which decide whether a sprite behind the background shows.
     */
    static void draw(GameBoyVideoRegisters registers, int line, SharedBytes vram, SharedBytes oam, int[] colours,
                     int[] tones) {
        int height = registers.has(GameBoyVideoRegisters.TALL_SPRITES) ? TALL : TILE_SIZE;
        Layers layers = new Layers(colours, tones, new boolean[WIDTH]);
        for (int sprite : inFrontFirst(oam, onLine(oam, line, height))) {
            drawOne(registers, sprite, line, height, vram, oam, layers);
        }
    }

    /** The sprites by X, then by OAM number: the one in front first. */
    private static int[] inFrontFirst(SharedBytes oam, int[] sprites) {
        return Arrays.stream(sprites).boxed()
                .sorted(Comparator.comparingInt((Integer sprite) -> oam.get(sprite * BYTES_EACH + 1))
                        .thenComparingInt(sprite -> sprite))
                .mapToInt(Integer::intValue).toArray();
    }

    /**
     * What decides which tile pixel a sprite pixel shows: the tile byte, the attribute byte and the height (8 or
     * 16).
     */
    record Shape(int tile, int attributes, int height) {
    }

    /**
     * The colour number (0 = transparent) of the pixel {@code pixel} of row {@code row} of a sprite as it is drawn:
     * after the flips, and with an 8 × 16 sprite on its even tile and the next one.
     */
    static int pixelColour(IntUnaryOperator vramByte, Shape shape, int row, int pixel) {
        int drawnRow = (shape.attributes() & Y_FLIP) != 0 ? shape.height() - 1 - row : row;
        int tile = shape.height() == TALL ? shape.tile() & EVEN_TILE : shape.tile();
        int start = GameBoyTiles.tileStart(tile, true) + (drawnRow / TILE_SIZE) * GameBoyTiles.BYTES_PER_TILE;
        int tileColumn = (shape.attributes() & X_FLIP) != 0 ? TILE_SIZE - 1 - pixel : pixel;
        return GameBoyTiles.colour(vramByte, start, drawnRow % TILE_SIZE, tileColumn);
    }

    /**
     * One sprite: a pixel already taken by a sprite in front stays; a non-transparent one takes it, even when it
     * then hides behind the background (so a sprite behind it cannot show through, as on a DMG).
     */
    private static void drawOne(GameBoyVideoRegisters registers, int sprite, int line, int height, SharedBytes vram,
                                SharedBytes oam, Layers layers) {
        int base = sprite * BYTES_EACH;
        int left = oam.get(base + 1) - X_OFFSET;
        int attributes = oam.get(base + 3);
        int row = line - (oam.get(base) - Y_OFFSET);
        Shape shape = new Shape(oam.get(base + 2), attributes, height);
        IntUnaryOperator vramByte = vram::get;
        int palette = (attributes & SECOND_PALETTE) != 0 ? registers.obp1() : registers.obp0();
        for (int pixel = 0; pixel < TILE_SIZE; pixel++) {
            int column = left + pixel;
            if (column < 0 || column >= WIDTH || layers.taken()[column]) {
                continue;
            }
            int colour = pixelColour(vramByte, shape, row, pixel);
            if (colour == TRANSPARENT) {
                continue;
            }
            layers.taken()[column] = true;
            if ((attributes & BEHIND_BACKGROUND) == 0 || layers.colours()[column] == 0) {
                layers.tones()[column] = GameBoyTiles.tone(palette, colour);
            }
        }
    }
}
