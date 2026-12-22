package cl.almejo.vsim.core.computer.gameboy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * What an inspector shows of a {@link GameBoyVideoState}: the tiles, the maps and the sprites as colour numbers, read
 * with the same decoding the video draws with (so a viewer can never disagree with the screen). Headless: the viewers
 * choose the colours.
 */
public final class GameBoyVideoView {

    /** The tiles from 8000 to 97FF (the 8800–8FFF ones are shared by the two numberings). */
    public static final int TILE_COUNT = 384;
    /** A tile is this many pixels wide and tall. */
    public static final int TILE_SIZE = GameBoyTiles.TILE_SIZE;
    /** The bytes of a tile and of one of its pixel rows. */
    public static final int BYTES_PER_TILE = GameBoyTiles.BYTES_PER_TILE;
    public static final int BYTES_PER_ROW = GameBoyTiles.BYTES_PER_ROW;
    /** The maps are this many tiles wide and tall, and so many pixels. */
    public static final int MAP_SIDE = GameBoyTiles.MAP_SIDE;
    public static final int MAP_PIXELS = MAP_SIDE * TILE_SIZE;
    /** The sprites of the OAM and the ones one line can show. */
    public static final int SPRITE_COUNT = GameBoySprites.COUNT;
    public static final int SPRITES_PER_LINE = GameBoySprites.PER_LINE;
    /** The screen's size in pixels. */
    public static final int SCREEN_WIDTH = GameBoyLinePixels.WIDTH;
    public static final int SCREEN_HEIGHT = GameBoyVideo.VISIBLE_LINES;

    private static final int TALL = 2 * TILE_SIZE;
    private static final int WINDOW_X_OFFSET = 7;

    private GameBoyVideoView() {
    }

    /** A sprite as the OAM keeps it: Y and X as stored (the screen position + 16 and + 8), the tile and the options. */
    public record Sprite(int number, int y, int x, int tile, int attributes, boolean onLine) {

        /** Flipped upside down. */
        public boolean flipY() {
            return (attributes & GameBoySprites.Y_FLIP) != 0;
        }

        /** Mirrored left to right. */
        public boolean flipX() {
            return (attributes & GameBoySprites.X_FLIP) != 0;
        }

        /** Behind the background's colours 1–3. */
        public boolean behindBackground() {
            return (attributes & GameBoySprites.BEHIND_BACKGROUND) != 0;
        }

        /** Painted with OBP1 (else OBP0). */
        public boolean secondPalette() {
            return (attributes & GameBoySprites.SECOND_PALETTE) != 0;
        }
    }

    /** The address of tile {@code number} (0–383) of the VRAM. */
    public static int tileAddress(int number) {
        return GameBoyTiles.VRAM_START + number * BYTES_PER_TILE;
    }

    /** The byte {@code index} (0–15) of tile {@code number} (0–383). */
    public static int tileByte(GameBoyVideoState state, int number, int index) {
        return state.vram().get(number * BYTES_PER_TILE + index);
    }

    /** The colour number (0–3, before any palette) of a pixel of tile {@code number} (0–383), as the bytes give it. */
    public static int tileColour(GameBoyVideoState state, int number, int row, int column) {
        return GameBoyTiles.colour(state.vram()::get, number * BYTES_PER_TILE, row, column);
    }

    /** The tone {@code palette} (BGP, OBP0 or OBP1) gives {@code colour}. */
    public static int tone(int palette, int colour) {
        return GameBoyTiles.tone(palette, colour);
    }

    /** Whether LCDC says the background uses the map at 9C00 (else 9800). */
    public static boolean backgroundMapHigh(GameBoyVideoState state) {
        return state.registers().has(GameBoyVideoRegisters.BACKGROUND_MAP_HIGH);
    }

    /** Whether LCDC says the window uses the map at 9C00 (else 9800). */
    public static boolean windowMapHigh(GameBoyVideoState state) {
        return state.registers().has(GameBoyVideoRegisters.WINDOW_MAP_HIGH);
    }

    /**
     * The colour number of pixel ({@code x}, {@code y}) of a 256 × 256 map, with the tile data area LCDC chooses
     * (8000 numbered 0–255, or 9000 numbered −128–127).
     */
    public static int mapColour(GameBoyVideoState state, boolean highMap, int x, int y) {
        IntUnaryOperator vramByte = state.vram()::get;
        int number = vramByte.applyAsInt(GameBoyTiles.map(highMap) + y / TILE_SIZE * MAP_SIDE + x / TILE_SIZE);
        boolean unsigned = state.registers().has(GameBoyVideoRegisters.TILES_UNSIGNED);
        return GameBoyTiles.colour(vramByte, GameBoyTiles.tileStart(number, unsigned), y % TILE_SIZE, x % TILE_SIZE);
    }

    /** The screen's left edge in the window's coordinates: WX − 7 (negative when WX is under 7). */
    public static int windowLeft(GameBoyVideoState state) {
        return state.registers().wx() - WINDOW_X_OFFSET;
    }

    /** Whether the window would show something: LCDC says so and WX, WY are on the screen. */
    public static boolean windowShown(GameBoyVideoState state) {
        return state.registers().has(GameBoyVideoRegisters.WINDOW_ON) && windowLeft(state) < SCREEN_WIDTH
                && state.registers().wy() < SCREEN_HEIGHT;
    }

    /** The sprites' height: 16 with LCDC bit 2, else 8. */
    public static int spriteHeight(GameBoyVideoState state) {
        return state.registers().has(GameBoyVideoRegisters.TALL_SPRITES) ? TALL : TILE_SIZE;
    }

    /** The 40 sprites of the OAM; {@code onLine} marks the (at most ten) the current line LY shows. */
    public static List<Sprite> sprites(GameBoyVideoState state) {
        IntUnaryOperator oamByte = state.oam()::get;
        int[] onLine = GameBoySprites.onLine(oamByte, state.line(), spriteHeight(state));
        List<Sprite> sprites = new ArrayList<>(SPRITE_COUNT);
        for (int number = 0; number < SPRITE_COUNT; number++) {
            int sprite = number;
            int base = number * GameBoySprites.BYTES_EACH;
            boolean shown = Arrays.stream(onLine).anyMatch(found -> found == sprite);
            sprites.add(new Sprite(number, oamByte.applyAsInt(base), oamByte.applyAsInt(base + 1),
                    oamByte.applyAsInt(base + 2), oamByte.applyAsInt(base + 3), shown));
        }
        return sprites;
    }

    /** The colour number (0 = transparent) of a pixel of {@code sprite} as it is drawn on the screen. */
    public static int spriteColour(GameBoyVideoState state, Sprite sprite, int row, int column) {
        return GameBoySprites.pixelColour(state.vram()::get,
                new GameBoySprites.Shape(sprite.tile(), sprite.attributes(), spriteHeight(state)), row, column);
    }
}
