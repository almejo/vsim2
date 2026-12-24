package cl.almejo.vsim.core.computer.gameboy;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.core.computer.gameboy.VideoBench.CYCLES_PER_FRAME;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.CYCLES_PER_LINE;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.LCDC;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.LCDC_ON;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.LY;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.LYC;
import static cl.almejo.vsim.core.computer.gameboy.VideoBench.STAT;
import static org.assertj.core.api.Assertions.assertThat;

/** Modes, lines, LY, STAT and its interrupt, the screen's writes and the screen turned off (spec §5, §12). */
class GameBoyVideoTimingTest {

    private static final int FRAME_INTERRUPT = 0b01;
    private static final int LINE_INTERRUPT = 0b10;

    /** The mode of every cycle of the first line after the screen is turned on, as a string of digits. */
    private static String modesOfOneLine(VideoBench bench) {
        StringBuilder modes = new StringBuilder();
        for (int cycle = 0; cycle < CYCLES_PER_LINE; cycle++) {
            bench.cycle();
            modes.append(bench.video.mode().number());
        }
        return modes.toString();
    }

    @Test
    void aVisibleLineIsTwentyCyclesOfModeTwoFortyThreeOfModeThreeAndFiftyOneOfModeZero() {
        VideoBench bench = new VideoBench();
        bench.poke(LCDC, LCDC_ON);

        assertThat(modesOfOneLine(bench)).isEqualTo("2".repeat(20) + "3".repeat(43) + "0".repeat(51));
        assertThat(modesOfOneLine(bench)).isEqualTo("2".repeat(20) + "3".repeat(43) + "0".repeat(51));
    }

    @Test
    void aFrameIs154LinesTheLastTenInModeOne() {
        VideoBench bench = new VideoBench();
        bench.poke(LCDC, LCDC_ON);
        List<Integer> lines = new ArrayList<>();
        for (int cycle = 0; cycle < CYCLES_PER_FRAME; cycle++) {
            bench.cycle();
            if (cycle % CYCLES_PER_LINE == 0) {
                lines.add(bench.video.read(LY));
                assertThat(bench.video.mode()).isEqualTo(bench.video.read(LY) < 144 ? GameBoyVideoMode.OAM_SCAN
                        : GameBoyVideoMode.VERTICAL_BLANK);
            }
        }
        bench.cycle();

        assertThat(lines).hasSize(154);
        for (int line = 0; line < 154; line++) {
            assertThat(lines.get(line)).isEqualTo(line);
        }
        assertThat(bench.video.read(LY)).isZero();
        assertThat(bench.video.mode()).isEqualTo(GameBoyVideoMode.OAM_SCAN);
    }

    @Test
    void eachVisibleLineSendsTwentyWritesOneEveryTwoCyclesOfModeThreeAndTheFrameStartsWithIni() {
        VideoBench bench = new VideoBench();
        bench.poke(LCDC, LCDC_ON);
        bench.cycles(CYCLES_PER_FRAME);

        List<Integer> writeCyclesOfLineThree = new ArrayList<>();
        int writes = 0;
        int starts = 0;
        for (int cycle = 0; cycle < CYCLES_PER_FRAME; cycle++) {
            GameBoyVideoOutput output = bench.outputs.get(cycle);
            if (output.pixels() != GameBoyVideoOutput.NONE) {
                writes++;
                if (cycle / CYCLES_PER_LINE == 3) {
                    writeCyclesOfLineThree.add(cycle % CYCLES_PER_LINE);
                }
            }
            if (output.frameStart()) {
                starts++;
                assertThat(cycle).isEqualTo(20);
                assertThat(output.pixels()).isNotEqualTo(GameBoyVideoOutput.NONE);
                assertThat(output.pixelColumn()).isZero();
            }
        }

        assertThat(writes).isEqualTo(144 * 20);
        assertThat(starts).isOne();
        List<Integer> expected = new ArrayList<>();
        for (int write = 0; write < 20; write++) {
            expected.add(20 + 2 * write);
        }
        assertThat(writeCyclesOfLineThree).isEqualTo(expected);
    }

    @Test
    void theFrameInterruptIsAOneCyclePulseWhenLine144Starts() {
        VideoBench bench = new VideoBench();
        bench.poke(LCDC, LCDC_ON);
        bench.cycles(2 * CYCLES_PER_FRAME);

        List<Integer> pulses = new ArrayList<>();
        for (int cycle = 0; cycle < bench.outputs.size(); cycle++) {
            if ((bench.outputs.get(cycle).interrupts() & FRAME_INTERRUPT) != 0) {
                pulses.add(cycle);
            }
        }

        assertThat(pulses).containsExactly(144 * CYCLES_PER_LINE, CYCLES_PER_FRAME + 144 * CYCLES_PER_LINE);
    }

    @Test
    void lyEqualsLycSetsStatBitTwoAndAsksForTheLineInterruptWhenBitSixIsOn() {
        VideoBench bench = new VideoBench();
        bench.poke(LYC, 5);
        bench.poke(STAT, 0x40);
        bench.poke(LCDC, LCDC_ON);
        List<Integer> pulses = new ArrayList<>();
        for (int cycle = 0; cycle < CYCLES_PER_FRAME; cycle++) {
            if ((bench.cycle().interrupts() & LINE_INTERRUPT) != 0) {
                pulses.add(cycle);
            }
            boolean coincidence = bench.video.read(LY) == 5;
            assertThat(bench.video.read(STAT) & 0b100).isEqualTo(coincidence ? 0b100 : 0);
        }

        assertThat(pulses).containsExactly(5 * CYCLES_PER_LINE);
    }

    @Test
    void theLineInterruptIsTheRisingEdgeOfTheSourcesSoTouchingSourcesAskOnlyOnce() {
        VideoBench bench = new VideoBench();
        bench.poke(LYC, 5);
        bench.poke(STAT, 0x48); // mode 0 and LY = LYC
        bench.poke(LCDC, LCDC_ON);
        int pulses = 0;
        for (int cycle = 0; cycle < CYCLES_PER_FRAME; cycle++) {
            if ((bench.cycle().interrupts() & LINE_INTERRUPT) != 0) {
                pulses++;
            }
        }

        // the mode 0 of line 4 runs into LY = LYC of line 5 and on to its own mode 0: one request, not three
        assertThat(pulses).isEqualTo(143);
    }

    @Test
    void statShowsTheModeAndKeepsOnlyItsSelectBitsAndLyIgnoresWrites() {
        VideoBench bench = new VideoBench();
        bench.poke(STAT, 0xFF);
        bench.poke(LY, 0x42);
        assertThat(bench.video.read(STAT)).isEqualTo(0x80 | 0x78 | 0b100); // LY 0 = LYC 0, mode 0 (off)
        assertThat(bench.video.read(LY)).isZero();

        bench.poke(LCDC, LCDC_ON);
        bench.cycles(30);

        assertThat(bench.video.read(STAT) & 0b11).isEqualTo(3);
    }

    @Test
    void withTheScreenOffNothingIsDrawnLyIsZeroTheModeIsZeroAndNothingIsBlocked() {
        VideoBench bench = new VideoBench();
        bench.cycles(CYCLES_PER_FRAME);

        assertThat(bench.outputs).allMatch(output -> output.pixels() == GameBoyVideoOutput.NONE
                && output.interrupts() == 0 && !output.frameStart());
        assertThat(bench.video.read(LY)).isZero();
        assertThat(bench.video.mode()).isEqualTo(GameBoyVideoMode.HORIZONTAL_BLANK);
        assertThat(bench.video.blocks(0x8000)).isFalse();
        assertThat(bench.video.blocks(0xFE00)).isFalse();
    }

    @Test
    void turningTheScreenOffOutsideVerticalBlankWorksButSaysSo() {
        VideoBench bench = new VideoBench();
        bench.poke(LCDC, LCDC_ON);
        bench.cycles(10);

        assertThat(bench.video.write(LCDC, 0x11)).isEqualTo(GameBoyVideoWrite.TURNED_OFF_OUTSIDE_VERTICAL_BLANK);
        assertThat(bench.video.read(LY)).isZero();
        assertThat(bench.video.mode()).isEqualTo(GameBoyVideoMode.HORIZONTAL_BLANK);

        bench.poke(LCDC, LCDC_ON);
        bench.cycles(144 * CYCLES_PER_LINE + 3);
        assertThat(bench.video.mode()).isEqualTo(GameBoyVideoMode.VERTICAL_BLANK);
        assertThat(bench.video.write(LCDC, 0x11)).isEqualTo(GameBoyVideoWrite.TAKEN);
    }
}
