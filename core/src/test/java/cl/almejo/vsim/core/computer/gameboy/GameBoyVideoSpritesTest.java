package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.Test;

import static cl.almejo.vsim.core.computer.gameboy.VideoBench.BGP;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.OBP0;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.OBP1;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sprites as Pan Docs says (OAM attributes: bit 7 behind the background, 6 Y flip, 5 X flip, 4 palette OBP1): colour
 * 0 transparent, ten per line in OAM order, the smaller X in front and then the lower OAM number, 8 × 16.
 */
class GameBoyVideoSpritesTest {

    private static final int TILES = 0x8000;
    private static final int IDENTITY = 0xE4;
    /** LCD, background and sprites on, 8 × 8. */
    private static final int SPRITES_ON = 0x93;
    /** The same, 8 × 16. */
    private static final int TALL_SPRITES_ON = 0x97;

    private static VideoBench bench() {
        VideoBench bench = new VideoBench();
        bench.poke(BGP, IDENTITY);
        bench.poke(OBP0, IDENTITY);
        bench.poke(OBP1, 0x1B);
        return bench;
    }

    /** Tile {@code tile}: column 0 colour 1, column 7 colour 2, row 7 colour 3, the rest 0 (transparent). */
    private static void markedTile(VideoBench bench, int tile) {
        bench.tile(TILES, tile, "10000002", "10000002", "10000002", "10000002", "10000002", "10000002",
                "10000002", "33333333");
    }

    @Test
    void aSpriteIsDrawnAtXMinusEightAndYMinusSixteenWithColourZeroTransparent() {
        VideoBench bench = bench();
        markedTile(bench, 1);
        bench.solidTile(TILES, 0, 0);
        bench.sprite(0, 10, 20, 1, 0x00);

        int[][] image = bench.frame(SPRITES_ON);

        assertThat(image[20][10]).isEqualTo(1);
        assertThat(image[20][17]).isEqualTo(2);
        assertThat(image[27][12]).isEqualTo(3);
        assertThat(image[20][12]).isZero();
        assertThat(image[19][10]).isZero();
    }

    @Test
    void theFlipsMirrorTheTileAndBitFourTakesObp1() {
        VideoBench bench = bench();
        markedTile(bench, 1);
        bench.sprite(0, 10, 20, 1, 0x20); // X flip
        bench.sprite(1, 40, 20, 1, 0x40); // Y flip
        bench.sprite(2, 70, 20, 1, 0x10); // OBP1: 1 → 2, 2 → 1, 3 → 0

        int[][] image = bench.frame(SPRITES_ON);

        assertThat(image[20][10]).isEqualTo(2);
        assertThat(image[20][17]).isEqualTo(1);
        assertThat(image[20][42]).isEqualTo(3);
        assertThat(image[27][40]).isEqualTo(1);
        assertThat(image[20][70]).isEqualTo(2);
        assertThat(image[20][77]).isEqualTo(1);
        assertThat(image[27][72]).isZero();
    }

    @Test
    void withBitSevenTheSpriteHidesBehindBackgroundColoursOneToThree() {
        VideoBench bench = bench();
        bench.solidTile(TILES, 1, 3);
        bench.solidTile(TILES, 2, 1);
        bench.tile(TILES, 3, "22222222", "22222222", "22222222", "22222222", "22222222", "22222222",
                "22222222", "22222222");
        bench.fillMap(0x9800, 0);
        bench.poke(0x9800 + 2 * 32 + 1, 2); // a background tile of colour 1 at (8, 16)
        bench.sprite(0, 4, 16, 3, 0x80);

        int[][] image = bench.frame(SPRITES_ON);

        assertThat(image[16][4]).isEqualTo(2); // over background colour 0
        assertThat(image[16][8]).isEqualTo(1); // behind background colour 1
    }

    @Test
    void theSmallerXIsInFrontAndOnTheSameXTheLowerOamNumber() {
        VideoBench bench = bench();
        bench.solidTile(TILES, 1, 1);
        bench.solidTile(TILES, 2, 2);
        bench.solidTile(TILES, 3, 3);
        bench.sprite(0, 14, 30, 1, 0);
        bench.sprite(1, 10, 30, 2, 0); // later in the OAM but further left: in front
        bench.sprite(2, 50, 30, 3, 0);
        bench.sprite(3, 50, 30, 1, 0); // same X as 2, later: behind

        int[][] image = bench.frame(SPRITES_ON);

        assertThat(image[30][14]).isEqualTo(2);
        assertThat(image[30][18]).isEqualTo(1);
        assertThat(image[30][50]).isEqualTo(3);
    }

    @Test
    void onlyTheFirstTenSpritesOfTheOamOnALineAreDrawnEvenIfSomeAreOffScreen() {
        VideoBench bench = bench();
        bench.solidTile(TILES, 1, 3);
        bench.sprite(0, -8, 40, 1, 0); // X = 0: off screen, but it counts
        for (int number = 1; number < 12; number++) {
            bench.sprite(number, number * 10, 40, 1, 0);
        }

        int[][] image = bench.frame(SPRITES_ON);

        for (int number = 1; number < 10; number++) {
            assertThat(image[40][number * 10]).as("sprite %d", number).isEqualTo(3);
        }
        assertThat(image[40][100]).isZero();
        assertThat(image[40][110]).isZero();
    }

    @Test
    void tallSpritesTakeTheEvenTileOnTopAndTheOddOneUnderAndFlipBoth() {
        VideoBench bench = bench();
        bench.solidTile(TILES, 4, 1);
        bench.solidTile(TILES, 5, 2);
        bench.sprite(0, 10, 50, 5, 0); // the low bit of the tile does not count
        bench.sprite(1, 30, 50, 4, 0x40);

        int[][] image = bench.frame(TALL_SPRITES_ON);

        assertThat(image[50][10]).isEqualTo(1);
        assertThat(image[65][10]).isEqualTo(2);
        assertThat(image[50][30]).isEqualTo(2);
        assertThat(image[65][30]).isEqualTo(1);
        assertThat(image[66][10]).isZero();
    }

    @Test
    void spritesAreOffWhenLcdcBitOneIsOff() {
        VideoBench bench = bench();
        bench.solidTile(TILES, 1, 3);
        bench.sprite(0, 10, 20, 1, 0);

        assertThat(bench.frame(0x91)[20][10]).isZero();
    }
}
