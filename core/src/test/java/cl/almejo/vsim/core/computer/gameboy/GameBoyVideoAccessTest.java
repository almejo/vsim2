package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.core.computer.gameboy.VideoBench.CYCLES_PER_FRAME;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.DMA;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.LCDC;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.LCDC_ON;
import static org.assertj.core.api.Assertions.assertThat;

/** What the processor can reach and when (VRAM blocked in mode 3, OAM in modes 2 and 3 and during DMA), and the DMA. */
class GameBoyVideoAccessTest {

    private static final int VRAM = 0x8123;
    private static final int OAM = 0xFE10;

    /** The bench with the screen on, 0x5A in VRAM and 0xA5 in OAM, run up to the first cycle of {@code mode}. */
    private static VideoBench inMode(GameBoyVideoMode mode) {
        VideoBench bench = new VideoBench();
        bench.poke(VRAM, 0x5A);
        bench.poke(OAM, 0xA5);
        bench.poke(LCDC, LCDC_ON);
        do {
            bench.cycle();
        } while (bench.video.mode() != mode);
        return bench;
    }

    @Test
    void vramIsBlockedOnlyInModeThreeAReadGivesFfAndAWriteIsLost() {
        for (GameBoyVideoMode mode : GameBoyVideoMode.values()) {
            VideoBench bench = inMode(mode);
            boolean blocked = mode == GameBoyVideoMode.DRAWING;

            assertThat(bench.video.blocks(VRAM)).as("%s", mode).isEqualTo(blocked);
            assertThat(bench.video.read(VRAM)).as("%s", mode).isEqualTo(blocked ? 0xFF : 0x5A);
            assertThat(bench.video.write(VRAM, 0x11)).isEqualTo(blocked ? GameBoyVideoWrite.BLOCKED
                    : GameBoyVideoWrite.TAKEN);
            bench.video.write(LCDC, 0x00);
            assertThat(bench.video.read(VRAM)).isEqualTo(blocked ? 0x5A : 0x11);
        }
    }

    @Test
    void oamIsBlockedInModesTwoAndThree() {
        for (GameBoyVideoMode mode : GameBoyVideoMode.values()) {
            VideoBench bench = inMode(mode);
            boolean blocked = mode == GameBoyVideoMode.OAM_SCAN || mode == GameBoyVideoMode.DRAWING;

            assertThat(bench.video.blocks(OAM)).as("%s", mode).isEqualTo(blocked);
            assertThat(bench.video.read(OAM)).as("%s", mode).isEqualTo(blocked ? 0xFF : 0xA5);
        }
    }

    @Test
    void theRegistersAreNeverBlocked() {
        VideoBench bench = inMode(GameBoyVideoMode.DRAWING);

        assertThat(bench.video.blocks(0xFF42)).isFalse();
        assertThat(bench.video.write(0xFF42, 7)).isEqualTo(GameBoyVideoWrite.TAKEN);
        assertThat(bench.video.read(0xFF42)).isEqualTo(7);
    }

    @Test
    void theDmaTakesTheBusOneCycleLaterAndCopies160BytesOnePerCycle() {
        VideoBench bench = new VideoBench();
        bench.answerDmaWith(address -> (address * 7) & 0xFF);
        bench.video.write(DMA, 0xC0);
        List<Integer> addresses = new ArrayList<>();
        int busy = 0;
        for (int cycle = 0; cycle < 200; cycle++) {
            GameBoyVideoOutput output = bench.cycle();
            if (output.dmaActive()) {
                busy++;
            }
            if (output.dmaAddress() != GameBoyVideoOutput.NONE) {
                addresses.add(output.dmaAddress());
            }
            if (cycle == 0) {
                assertThat(output.dmaActive()).isTrue();
                assertThat(output.dmaAddress()).isEqualTo(GameBoyVideoOutput.NONE);
                assertThat(bench.video.blocks(OAM)).isTrue();
            }
        }

        assertThat(busy).isEqualTo(161);
        assertThat(addresses).hasSize(160);
        assertThat(addresses.get(0)).isEqualTo(0xC000);
        assertThat(addresses.get(159)).isEqualTo(0xC09F);
        for (int index = 0; index < 160; index++) {
            assertThat(bench.video.read(0xFE00 + index)).isEqualTo(((0xC000 + index) * 7) & 0xFF);
        }
        assertThat(bench.video.blocks(OAM)).isFalse();
        assertThat(bench.video.read(DMA)).isEqualTo(0xC0);
    }

    @Test
    void aDmaFromTheVideosOwnVramReadsItInside() {
        VideoBench bench = new VideoBench();
        bench.poke(0x8800, 0x12);
        bench.poke(0x889F, 0x34);
        bench.answerDmaWith(address -> 0x77);
        bench.video.write(DMA, 0x88);

        bench.cycles(170);

        assertThat(bench.outputs.get(1).dmaAddress()).isEqualTo(0x8800);
        assertThat(bench.outputs.get(1).dmaReadsInside()).isTrue();
        assertThat(bench.video.read(0xFE00)).isEqualTo(0x12);
        assertThat(bench.video.read(0xFE9F)).isEqualTo(0x34);
    }

    @Test
    void savingAndRestoringAtAnyCycleGivesTheSameRun() {
        VideoBench reference = new VideoBench();
        reference.solidTile(0x8000, 1, 2);
        reference.sprite(0, 20, 20, 1, 0);
        reference.poke(LCDC, 0x93);
        reference.cycles(500);
        GameBoyVideoState saved = reference.video.state();
        reference.video.write(DMA, 0xC0);
        reference.cycles(CYCLES_PER_FRAME);
        List<GameBoyVideoOutput> after = List.copyOf(reference.outputs.subList(500, reference.outputs.size()));

        reference.video.restore(saved);
        assertThat(reference.video.state()).isEqualTo(saved);
        reference.outputs.clear();
        reference.video.write(DMA, 0xC0);
        reference.cycles(CYCLES_PER_FRAME);

        assertThat(reference.outputs).isEqualTo(after);
    }

    @Test
    void aSavedStateDoesNotChangeWhenTheVideoWritesItsVramLater() {
        VideoBench bench = new VideoBench();
        bench.poke(0x8000, 1);
        GameBoyVideoState saved = bench.video.state();

        bench.poke(0x8000, 2);
        bench.poke(0xFE00, 3);

        assertThat(saved.vram().get(0)).isEqualTo(1);
        assertThat(saved.oam().get(0)).isZero();
        assertThat(bench.video.state().vram().get(0)).isEqualTo(2);
    }
}
