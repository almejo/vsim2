package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.Test;

import static cl.almejo.vsim.core.computer.gameboy.VideoBench.BGP;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.HEIGHT;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.SCX;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.SCY;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.WIDTH;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.WX;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.WY;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The background, the window and the palettes, from a known VRAM to a known 160 × 144 image of colour numbers. The
 * expected images are made from the rule in words, not by the renderer's code.
 */
class GameBoyVideoImageTest {

    private static final int TILES_AT_8000 = 0x8000;
    private static final int MAP_9800 = 0x9800;
    private static final int MAP_9C00 = 0x9C00;
    /** Identity palette: colour n is tone n. */
    private static final int IDENTITY = 0xE4;

    /** Tile 1: its row y has colour (x + y) % 4 at column x, so every pixel of the tile says where it is. */
    private static void diagonalTile(VideoBench bench, int base, int tile) {
        String[] rows = new String[8];
        for (int y = 0; y < 8; y++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < 8; x++) {
                row.append((x + y) % 4);
            }
            rows[y] = row.toString();
        }
        bench.tile(base, tile, rows);
    }

    /** A checkerboard map: tile 1 where (column + row) of the map is even, tile 2 elsewhere. */
    private static void checkerboard(VideoBench bench, int map, int even, int odd) {
        for (int row = 0; row < 32; row++) {
            for (int column = 0; column < 32; column++) {
                bench.poke(map + row * 32 + column, (row + column) % 2 == 0 ? even : odd);
            }
        }
    }

    /** The colour of the background point (x, y) of the 256 × 256 map built by the checkerboard of diagonal / 3s. */
    private static int checkerboardPoint(int x, int y) {
        boolean even = (x / 8 + y / 8) % 2 == 0;
        return even ? (x % 8 + y % 8) % 4 : 3;
    }

    private static VideoBench checkerboardBench() {
        VideoBench bench = new VideoBench();
        bench.poke(BGP, IDENTITY);
        diagonalTile(bench, TILES_AT_8000, 1);
        bench.solidTile(TILES_AT_8000, 2, 3);
        checkerboard(bench, MAP_9800, 1, 2);
        return bench;
    }

    @Test
    void aKnownVramGivesAKnownImage() {
        VideoBench bench = checkerboardBench();

        int[][] image = bench.frame(0x91);

        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                assertThat(image[y][x]).as("(%d, %d)", x, y).isEqualTo(checkerboardPoint(x, y));
            }
        }
    }

    @Test
    void theBackgroundScrollsAndWrapsAt256() {
        VideoBench bench = checkerboardBench();
        bench.poke(SCX, 250);
        bench.poke(SCY, 200);

        int[][] image = bench.frame(0x91);

        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                assertThat(image[y][x]).as("(%d, %d)", x, y)
                        .isEqualTo(checkerboardPoint((x + 250) % 256, (y + 200) % 256));
            }
        }
    }

    @Test
    void theSignedTileAddressingTakesTile0At9000AndTile80At8800() {
        VideoBench bench = new VideoBench();
        bench.poke(BGP, IDENTITY);
        bench.solidTile(0x9000, 0, 1);
        bench.solidTile(0x8800, 0, 2);
        checkerboard(bench, MAP_9800, 0x00, 0x80);

        int[][] image = bench.frame(0x81); // LCDC bit 4 off: tiles from 8800, signed

        assertThat(image[0][0]).isEqualTo(1);
        assertThat(image[0][8]).isEqualTo(2);
        assertThat(image[8][0]).isEqualTo(2);
    }

    @Test
    void theSecondMapIsUsedWhenLcdcBitThreeIsOn() {
        VideoBench bench = new VideoBench();
        bench.poke(BGP, IDENTITY);
        bench.solidTile(TILES_AT_8000, 1, 1);
        bench.solidTile(TILES_AT_8000, 2, 2);
        bench.fillMap(MAP_9800, 1);
        bench.fillMap(MAP_9C00, 2);

        assertThat(bench.frame(0x99)[50][50]).isEqualTo(2);
    }

    @Test
    void thePaletteTurnsColourNumbersIntoTones() {
        VideoBench bench = checkerboardBench();
        bench.poke(BGP, 0x1B); // 0 → 3, 1 → 2, 2 → 1, 3 → 0

        int[][] image = bench.frame(0x91);

        assertThat(image[0][0]).isEqualTo(3);
        assertThat(image[0][1]).isEqualTo(2);
        assertThat(image[0][2]).isEqualTo(1);
        assertThat(image[0][3]).isEqualTo(0);
        assertThat(image[0][8]).isEqualTo(0);
    }

    @Test
    void theWindowStartsAtWxMinusSevenAndWyAndCountsItsOwnLines() {
        VideoBench bench = new VideoBench();
        bench.poke(BGP, IDENTITY);
        bench.fillMap(MAP_9800, 0);
        diagonalTile(bench, TILES_AT_8000, 1);
        bench.fillMap(MAP_9C00, 1);
        bench.poke(WX, 7 + 80);
        bench.poke(WY, 72);

        int[][] image = bench.frame(0xF1); // window on, window map 9C00

        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int expected = x >= 80 && y >= 72 ? ((x - 80) % 8 + (y - 72) % 8) % 4 : 0;
                assertThat(image[y][x]).as("(%d, %d)", x, y).isEqualTo(expected);
            }
        }
    }

    @Test
    void withBackgroundOffTheBackgroundAndTheWindowAreBlank() {
        VideoBench bench = checkerboardBench();
        bench.poke(BGP, 0xFF);
        bench.poke(WX, 7);

        int[][] image = bench.frame(0xB0); // bit 0 off, window on

        for (int[] row : image) {
            assertThat(row).containsOnly(0);
        }
    }
}
