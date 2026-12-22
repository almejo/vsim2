package cl.almejo.vsim.core.computer.gameboy;

import static cl.almejo.vsim.core.computer.gameboy.GameBoyTiles.MAP_SIDE;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyTiles.TILE_SIZE;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.BACKGROUND_MAP_HIGH;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.BACKGROUND_ON;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.SPRITES_ON;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.TILES_UNSIGNED;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.WINDOW_MAP_HIGH;
import static cl.almejo.vsim.core.computer.gameboy.GameBoyVideoRegisters.WINDOW_ON;

/**
 * Draws one line of the screen as a DMG does, all at once (spec §5: at the start of mode 3, no mid-line effects):
 * the background with SCX/SCY wrapping at 256, the window from (WX − 7, WY) with its own line counter, then up to ten
 * sprites ({@link GameBoySprites}). Adapted from OSOM's {@code GPU.renderBackground} and {@code renderWindow}.
 */
final class GameBoyLineRenderer {

    /** The window's left edge is WX minus this. */
    static final int WINDOW_X_OFFSET = 7;
    private static final int WIDTH = GameBoyLinePixels.WIDTH;
    private static final int MAP_PIXELS = MAP_SIDE * TILE_SIZE;
    private static final int WRAP = MAP_PIXELS - 1;

    /** The line drawn and whether the window was on it (then its line counter moves on). */
    record Line(GameBoyLinePixels pixels, boolean windowDrawn) {
    }

    private GameBoyLineRenderer() {
    }

    /** Line {@code line} with {@code registers}; {@code windowLine} is the window's own line counter. */
    static Line render(GameBoyVideoRegisters registers, int line, int windowLine, SharedBytes vram, SharedBytes oam) {
        int[] colours = new int[WIDTH];
        boolean windowDrawn = false;
        if (registers.has(BACKGROUND_ON)) {
            background(registers, line, vram, colours);
            windowDrawn = window(registers, line, windowLine, vram, colours);
        }
        int[] tones = new int[WIDTH];
        for (int column = 0; column < WIDTH; column++) {
            tones[column] = registers.has(BACKGROUND_ON) ? GameBoyTiles.tone(registers.bgp(), colours[column]) : 0;
        }
        if (registers.has(SPRITES_ON)) {
            GameBoySprites.draw(registers, line, vram, oam, colours, tones);
        }
        return new Line(GameBoyLinePixels.of(tones), windowDrawn);
    }

    private static void background(GameBoyVideoRegisters registers, int line, SharedBytes vram, int[] colours) {
        int mapY = (line + registers.scy()) & WRAP;
        int map = GameBoyTiles.map(registers.has(BACKGROUND_MAP_HIGH));
        for (int column = 0; column < WIDTH; column++) {
            int mapX = (column + registers.scx()) & WRAP;
            colours[column] = mapPoint(registers, vram, map, mapX, mapY);
        }
    }

    /** Draws the window over the background where it is; whether it was on this line. */
    private static boolean window(GameBoyVideoRegisters registers, int line, int windowLine, SharedBytes vram,
                                  int[] colours) {
        int left = registers.wx() - WINDOW_X_OFFSET;
        if (!registers.has(WINDOW_ON) || line < registers.wy() || left >= WIDTH) {
            return false;
        }
        int map = GameBoyTiles.map(registers.has(WINDOW_MAP_HIGH));
        for (int column = Math.max(0, left); column < WIDTH; column++) {
            colours[column] = mapPoint(registers, vram, map, column - left, windowLine);
        }
        return true;
    }

    /** The colour number of point (x, y), each 0–255, of the map at {@code map}. */
    private static int mapPoint(GameBoyVideoRegisters registers, SharedBytes vram, int map, int x, int y) {
        int number = vram.get(map + (y / TILE_SIZE) * MAP_SIDE + x / TILE_SIZE);
        int start = GameBoyTiles.tileStart(number, registers.has(TILES_UNSIGNED));
        return GameBoyTiles.colour(vram, start, y % TILE_SIZE, x % TILE_SIZE);
    }
}
