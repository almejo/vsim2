package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class GameBoyLineRendererTest {

    private static final int IDENTITY_PALETTE = 0xE4;
    private static final int WINDOW_X_OFFSET = 7;
    private static final int WRAP = 0xFF;

    /**
     * Every pixel of the background and the window, with random tiles, maps, scrolls and window places, is the colour
     * Pan Docs gives for that point: the map's tile number, the tile's row, the pixel's bit (worked out here pixel by
     * pixel, the plain way).
     */
    @Test
    void eachPixelOfTheBackgroundAndTheWindowIsTheColourOfItsPointInTheMap() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            SharedBytes vram = new SharedBytes(GameBoyTiles.VRAM_SIZE, 256);
            for (int index = 0; index < GameBoyTiles.VRAM_SIZE; index++) {
                vram.set(index, random.nextInt(256));
            }
            int lcdc = GameBoyVideoRegisters.LCD_ON | GameBoyVideoRegisters.BACKGROUND_ON
                    | random.nextInt(2) * GameBoyVideoRegisters.TILES_UNSIGNED
                    | random.nextInt(2) * GameBoyVideoRegisters.BACKGROUND_MAP_HIGH
                    | random.nextInt(2) * GameBoyVideoRegisters.WINDOW_ON
                    | random.nextInt(2) * GameBoyVideoRegisters.WINDOW_MAP_HIGH;
            GameBoyVideoRegisters registers = GameBoyVideoRegisters.AFTER_BIOS
                    .with(GameBoyVideoRegisters.LCDC, lcdc)
                    .with(GameBoyVideoRegisters.BGP, IDENTITY_PALETTE)
                    .with(GameBoyVideoRegisters.SCX, random.nextInt(256))
                    .with(GameBoyVideoRegisters.SCY, random.nextInt(256))
                    .with(GameBoyVideoRegisters.WX, random.nextInt(176))
                    .with(GameBoyVideoRegisters.WY, random.nextInt(150));
            int line = random.nextInt(144);
            int windowLine = random.nextInt(144);
            GameBoyLineRenderer.Line drawn = GameBoyLineRenderer.render(registers, line, windowLine, vram,
                    new SharedBytes(GameBoyVideo.OAM_SIZE, 32));
            for (int column = 0; column < GameBoyLinePixels.WIDTH; column++) {
                assertThat(drawn.pixels().tone(column)).as("round %d column %d", round, column)
                        .isEqualTo(expected(registers, vram, line, windowLine, column));
            }
        }
    }

    private static int expected(GameBoyVideoRegisters registers, SharedBytes vram, int line, int windowLine,
                                int column) {
        int left = registers.wx() - WINDOW_X_OFFSET;
        boolean window = registers.has(GameBoyVideoRegisters.WINDOW_ON) && line >= registers.wy()
                && left < GameBoyLinePixels.WIDTH && column >= left;
        if (window) {
            return point(registers, vram, registers.has(GameBoyVideoRegisters.WINDOW_MAP_HIGH), column - left,
                    windowLine);
        }
        return point(registers, vram, registers.has(GameBoyVideoRegisters.BACKGROUND_MAP_HIGH),
                (column + registers.scx()) & WRAP, (line + registers.scy()) & WRAP);
    }

    private static int point(GameBoyVideoRegisters registers, SharedBytes vram, boolean highMap, int x, int y) {
        int number = vram.get(GameBoyTiles.map(highMap) + (y / 8) * 32 + x / 8);
        int start = GameBoyTiles.tileStart(number, registers.has(GameBoyVideoRegisters.TILES_UNSIGNED));
        return GameBoyTiles.colour(vram, start, y % 8, x % 8);
    }
}
