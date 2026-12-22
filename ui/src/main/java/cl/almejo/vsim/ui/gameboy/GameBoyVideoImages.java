package cl.almejo.vsim.ui.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoView;

import java.util.Arrays;

/**
 * The tones (0–3 after the palette, or {@link GameBoyTones#TRANSPARENT}) of what the viewers draw, row by row, from a
 * video state; the colour numbers come from {@link GameBoyVideoView}, which decodes them as the video does.
 */
final class GameBoyVideoImages {

    /** The tiles of the grid, in this many columns. */
    static final int GRID_COLUMNS = 16;
    static final int GRID_ROWS = GameBoyVideoView.TILE_COUNT / GRID_COLUMNS;

    private GameBoyVideoImages() {
    }

    /** Tile {@code number} (0–383) with the background palette: 8 × 8 tones. */
    static int[] tile(GameBoyVideoState state, int number) {
        int side = GameBoyVideoView.TILE_SIZE;
        int[] tones = new int[side * side];
        for (int row = 0; row < side; row++) {
            for (int column = 0; column < side; column++) {
                tones[row * side + column] = GameBoyVideoView.tone(state.registers().bgp(),
                        GameBoyVideoView.tileColour(state, number, row, column));
            }
        }
        return tones;
    }

    /** All the tiles side by side, {@link #GRID_COLUMNS} to a row, with the background palette. */
    static int[] tileGrid(GameBoyVideoState state) {
        int side = GameBoyVideoView.TILE_SIZE;
        int width = GRID_COLUMNS * side;
        int[] tones = new int[width * GRID_ROWS * side];
        for (int number = 0; number < GameBoyVideoView.TILE_COUNT; number++) {
            int[] tile = tile(state, number);
            int left = number % GRID_COLUMNS * side;
            int top = number / GRID_COLUMNS * side;
            for (int row = 0; row < side; row++) {
                System.arraycopy(tile, row * side, tones, (top + row) * width + left, side);
            }
        }
        return tones;
    }

    /** The whole background map (256 × 256), with the tile data area and the palette the registers say. */
    static int[] background(GameBoyVideoState state) {
        int side = GameBoyVideoView.MAP_PIXELS;
        boolean high = GameBoyVideoView.backgroundMapHigh(state);
        int[] tones = new int[side * side];
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                tones[y * side + x] = GameBoyVideoView.tone(state.registers().bgp(),
                        GameBoyVideoView.mapColour(state, high, x, y));
            }
        }
        return tones;
    }

    /**
     * The window as the screen would show it (160 × 144): its map from its left edge (WX − 7) and its top (WY),
     * everything else transparent; all transparent when the window is off or off the screen.
     */
    static int[] window(GameBoyVideoState state) {
        int width = GameBoyVideoView.SCREEN_WIDTH;
        int[] tones = new int[width * GameBoyVideoView.SCREEN_HEIGHT];
        Arrays.fill(tones, GameBoyTones.TRANSPARENT);
        if (!GameBoyVideoView.windowShown(state)) {
            return tones;
        }
        int left = GameBoyVideoView.windowLeft(state);
        int top = state.registers().wy();
        boolean high = GameBoyVideoView.windowMapHigh(state);
        for (int y = top; y < GameBoyVideoView.SCREEN_HEIGHT; y++) {
            for (int x = Math.max(left, 0); x < width; x++) {
                tones[y * width + x] = GameBoyVideoView.tone(state.registers().bgp(),
                        GameBoyVideoView.mapColour(state, high, x - left, y - top));
            }
        }
        return tones;
    }

    /** A sprite as it shows on the screen (8 wide, 8 or 16 tall): flipped, with its palette, colour 0 transparent. */
    static int[] sprite(GameBoyVideoState state, GameBoyVideoView.Sprite sprite) {
        int side = GameBoyVideoView.TILE_SIZE;
        int height = GameBoyVideoView.spriteHeight(state);
        int palette = sprite.secondPalette() ? state.registers().obp1() : state.registers().obp0();
        int[] tones = new int[side * height];
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < side; column++) {
                int colour = GameBoyVideoView.spriteColour(state, sprite, row, column);
                tones[row * side + column] = colour == 0 ? GameBoyTones.TRANSPARENT
                        : GameBoyVideoView.tone(palette, colour);
            }
        }
        return tones;
    }
}
