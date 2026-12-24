package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.Test;

import java.util.List;

import static cl.almejo.vsim.core.computer.gameboy.VideoBench.LCDC;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.WX;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.WY;
import static org.assertj.core.api.Assertions.assertThat;

/** What the inspector's viewers read: the same colour numbers the video draws with. */
class GameBoyVideoViewTest {

    @Test
    void aTileHasItsAddressItsBytesAndItsColourNumbers() {
        VideoBench bench = new VideoBench();
        bench.tile(0x8000, 5, "01230123", "00000000", "00000000", "00000000", "00000000", "00000000", "00000000",
                "33333333");

        GameBoyVideoState state = bench.video.state();

        assertThat(GameBoyVideoView.tileAddress(5)).isEqualTo(0x8050);
        assertThat(GameBoyVideoView.tileByte(state, 5, 0)).isEqualTo(0b01010101);
        assertThat(GameBoyVideoView.tileByte(state, 5, 1)).isEqualTo(0b00110011);
        assertThat(GameBoyVideoView.tileColour(state, 5, 0, 2)).isEqualTo(2);
        assertThat(GameBoyVideoView.tileColour(state, 5, 7, 7)).isEqualTo(3);
        assertThat(GameBoyVideoView.tileColour(state, 5, 3, 0)).isZero();
    }

    @Test
    void aMapPixelUsesTheTileAreaLcdcChooses() {
        VideoBench bench = new VideoBench();
        bench.solidTile(0x8000, 1, 2);
        bench.solidTile(0x9000, 1, 3);
        bench.poke(0x9800 + 33, 1);
        bench.poke(LCDC, 0x91);
        GameBoyVideoState unsigned = bench.video.state();
        bench.poke(LCDC, 0x81);
        GameBoyVideoState signed = bench.video.state();

        assertThat(GameBoyVideoView.mapColour(unsigned, false, 8, 8)).isEqualTo(2);
        assertThat(GameBoyVideoView.mapColour(signed, false, 8, 8)).isEqualTo(3);
        assertThat(GameBoyVideoView.mapColour(unsigned, true, 8, 8)).isZero();
    }

    @Test
    void theWindowIsShownOnlyWhenOnAndOnTheScreen() {
        VideoBench bench = new VideoBench();
        bench.poke(WY, 10);
        bench.poke(WX, 7);
        bench.poke(LCDC, 0x91);
        assertThat(GameBoyVideoView.windowShown(bench.video.state())).isFalse();
        bench.poke(LCDC, 0xB1);
        GameBoyVideoState on = bench.video.state();
        bench.poke(WX, 167);
        assertThat(GameBoyVideoView.windowShown(on)).isTrue();
        assertThat(GameBoyVideoView.windowLeft(on)).isZero();
        assertThat(GameBoyVideoView.windowShown(bench.video.state())).isFalse();
    }

    @Test
    void spritesHaveTheirFieldsFlagsAndTheOnesOnTheLineAreMarked() {
        VideoBench bench = new VideoBench();
        bench.tile(0x8000, 1, "10000002", "00000000", "00000000", "00000000", "00000000", "00000000", "00000000",
                "00000000");
        bench.sprite(3, 20, 30, 1, 0x20 | 0x10);
        bench.sprite(4, 100, 0, 1, 0x00);
        bench.poke(LCDC, 0x91);

        List<GameBoyVideoView.Sprite> sprites = GameBoyVideoView.sprites(bench.video.state());

        assertThat(sprites).hasSize(40);
        GameBoyVideoView.Sprite sprite = sprites.get(3);
        assertThat(sprite.y()).isEqualTo(46);
        assertThat(sprite.x()).isEqualTo(28);
        assertThat(sprite.tile()).isEqualTo(1);
        assertThat(sprite.flipX()).isTrue();
        assertThat(sprite.secondPalette()).isTrue();
        assertThat(sprite.flipY()).isFalse();
        assertThat(sprite.behindBackground()).isFalse();
        assertThat(sprites.stream().filter(GameBoyVideoView.Sprite::onLine).map(GameBoyVideoView.Sprite::number))
                .containsExactly(4);
    }

    @Test
    void aMirroredSpriteReadsTheTileMirroredAndATallOneUsesTwoTiles() {
        VideoBench bench = new VideoBench();
        bench.tile(0x8000, 2, "10000000", "00000000", "00000000", "00000000", "00000000", "00000000", "00000000",
                "00000000");
        bench.solidTile(0x8000, 3, 3);
        bench.sprite(0, 20, 30, 2, 0x20);
        bench.sprite(1, 20, 30, 3, 0x00);
        bench.poke(LCDC, 0x97);

        GameBoyVideoState state = bench.video.state();
        List<GameBoyVideoView.Sprite> sprites = GameBoyVideoView.sprites(state);

        assertThat(GameBoyVideoView.spriteHeight(state)).isEqualTo(16);
        assertThat(GameBoyVideoView.spriteColour(state, sprites.get(0), 0, 7)).isEqualTo(1);
        assertThat(GameBoyVideoView.spriteColour(state, sprites.get(0), 0, 0)).isZero();
        assertThat(GameBoyVideoView.spriteColour(state, sprites.get(1), 9, 3)).isEqualTo(3);
        assertThat(GameBoyVideoView.tone(0b11100100, 2)).isEqualTo(2);
        assertThat(GameBoyVideoView.backgroundMapHigh(state)).isFalse();
    }
}
