package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoMode;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «Video Game Boy» on the engine (spec §3, §5): DI only on a read of its addresses, writes taken at the edge, the
 * real pixel screen fed by D, WE and INI, the interrupt pulses, the DMA taking and releasing A and RD, the warnings,
 * and «volver atrás».
 */
class GameBoyVideoPartTest {

    private static final int LCDC = 0xFF40;
    private static final int SCY = 0xFF42;
    private static final int LY = 0xFF44;
    private static final int DMA = 0xFF46;
    private static final int BGP = 0xFF47;
    private static final int CYCLES_PER_LINE = 114;
    /** DMA = 1: the cycle in which the processor lets go of the bus, then one for each of the 160 bytes. */
    private static final int DMA_CYCLES = 161;
    /** Enough edges for a DMA to start, end and leave the bus. */
    private static final int EDGES_PAST_THE_DMA = 170;
    private static final long HISTORY_LIMIT = 64L * 1024 * 1024;

    private static List<GameBoyVideoProblem> problems(GameBoyVideoRig rig) {
        return rig.engine().snapshot().problems().stream().filter(GameBoyVideoProblem.class::isInstance)
                .map(GameBoyVideoProblem.class::cast).toList();
    }

    @Test
    void diIsZOffItsAddressesAndWithoutRdAndTheRegisterOnARead() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);

        assertThat(rig.read(0xC000).isFullyHighImpedance()).isTrue();
        rig.bus(BGP, false, false, 0);
        assertThat(rig.net("dataIn").isFullyHighImpedance()).isTrue();
        assertThat(rig.read(BGP)).isEqualTo(Value.of(8, 0xFC));
        assertThat(rig.read(LY)).isEqualTo(Value.of(8, 0));
    }

    @Test
    void aWriteIsTakenAtTheEdgeAndReadBackAfterIt() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);
        rig.bus(SCY, false, true, 0x12);
        assertThat(rig.shown().video().registers().scy()).isZero();

        rig.edge();
        rig.idle();

        assertThat(rig.read(SCY)).isEqualTo(Value.of(8, 0x12));
    }

    @Test
    void thePixelScreenOnTheSameClockGetsTheImageFromDWeAndIni() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);
        rig.write(LCDC, 0x00);
        rig.write(BGP, 0xE4);
        for (int index = 0; index < 16; index++) {
            rig.write(0x8010 + index, 0xFF); // tile 1: every pixel colour 3
        }
        for (int column = 0; column < 20; column += 2) {
            rig.write(0x9800 + column, 1);
        }
        rig.write(LCDC, 0x91);
        rig.edges(154 * CYCLES_PER_LINE);

        VisibleState.PixelScreenState screen = rig.screen();
        for (int x = 0; x < 160; x++) {
            int expected = (x / 8) % 2 == 0 ? 3 : 0;
            assertThat(screen.image().number(x, 0)).as("column %d", x).isEqualTo(expected);
            assertThat(screen.image().number(x, 7)).as("column %d", x).isEqualTo(expected);
            assertThat(screen.image().number(x, 8)).as("column %d", x).isZero();
        }
        assertThat(screen.cursorColumn()).isZero();
        assertThat(screen.cursorRow()).isZero();
    }

    @Test
    void theFrameInterruptIsAOneCyclePulseOnIntBitZero() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);
        rig.write(LCDC, 0x00);
        rig.write(LCDC, 0x91);

        rig.edges(144 * CYCLES_PER_LINE - 1);
        assertThat(rig.net("interrupts")).isEqualTo(Value.of(2, 0));
        rig.edge();
        assertThat(rig.net("interrupts")).isEqualTo(Value.of(2, 1));
        rig.edge();
        assertThat(rig.net("interrupts")).isEqualTo(Value.of(2, 0));
    }

    @Test
    void theDmaRaisesDmaTakesAOneCycleLaterCopiesTheBytesAndReleasesA() {
        GameBoyVideoRig rig = new GameBoyVideoRig("@C000 11 22 33 @C09F 99");
        rig.bus(DMA, false, true, 0xC0);
        rig.edge();
        rig.set("address", Value.highImpedance(16)); // the processor lets go of the bus when it sees DMA
        rig.idle();

        assertThat(rig.net("dma")).isEqualTo(Value.ONE);
        assertThat(rig.net("address").isFullyHighImpedance()).isTrue();
        List<Long> addresses = new ArrayList<>();
        int busy = 1;
        for (int cycle = 0; cycle < 170; cycle++) {
            rig.edge();
            if (rig.net("dma").equals(Value.ONE)) {
                busy++;
                addresses.add(rig.net("address").bits());
            }
        }

        assertThat(busy).isEqualTo(161);
        assertThat(addresses.get(0)).isEqualTo(0xC000L);
        assertThat(addresses.get(159)).isEqualTo(0xC09FL);
        assertThat(rig.net("address").isFullyHighImpedance()).isTrue();
        assertThat(rig.shown().video().oam().get(0)).isEqualTo(0x11);
        assertThat(rig.shown().video().oam().get(2)).isEqualTo(0x33);
        assertThat(rig.shown().video().oam().get(159)).isEqualTo(0x99);
        assertThat(problems(rig)).isEmpty();
    }

    @ParameterizedTest(name = "from {0}00")
    @ValueSource(strings = {"01", "7F", "A0", "C0", "DF"})
    void theDmaAsksWithRdForEachByteOfTheCartridgeAndTheWorkRamAndThenLetsRdGo(String page) {
        GameBoyVideoRig rig = new GameBoyVideoRig("@0000 11");

        List<Value> strobes = strobesOfADmaFrom(rig, Integer.parseInt(page, 16));

        assertThat(strobes).hasSize(DMA_CYCLES);
        assertThat(strobes.get(0).isFullyHighImpedance()).as("the free cycle").isTrue();
        assertThat(strobes.subList(1, DMA_CYCLES)).containsOnly(Value.ONE);
        assertThat(rig.net("read").isFullyHighImpedance()).as("RD after the DMA").isTrue();
    }

    @ParameterizedTest(name = "from {0}00")
    @ValueSource(strings = {"80", "FE", "E0", "FF"})
    void theDmaLeavesRdAloneForItsOwnBytesAndForAddressesOfNeitherTheCartridgeNorTheWorkRam(String page) {
        assertThat(strobesOfADmaFrom(new GameBoyVideoRig("@0000 11"), Integer.parseInt(page, 16))).hasSize(DMA_CYCLES)
                .allSatisfy(strobe -> assertThat(strobe.isFullyHighImpedance()).isTrue());
    }

    /** RD in each cycle with DMA = 1, on a bus the processor let go; it runs on until after the DMA. */
    private static List<Value> strobesOfADmaFrom(GameBoyVideoRig rig, int page) {
        rig.bus(DMA, false, true, page);
        rig.edge();
        rig.idle();
        rig.set("address", Value.highImpedance(16));
        rig.set("read", Value.highImpedance(1));
        List<Value> strobes = new ArrayList<>();
        for (int cycle = 0; cycle < EDGES_PAST_THE_DMA; cycle++) {
            if (rig.net("dma").equals(Value.ONE)) {
                strobes.add(rig.net("read"));
            }
            rig.edge();
        }
        return strobes;
    }

    @Test
    void aDmaThatReadsAnAddressNobodyAnswersStoresFfAndSaysSo() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);
        rig.write(DMA, 0xC0);
        rig.set("address", Value.highImpedance(16));

        rig.edges(170);

        assertThat(rig.shown().video().oam().get(0)).isEqualTo(0xFF);
        assertThat(problems(rig)).extracting(GameBoyVideoProblem::cause)
                .containsExactly(GameBoyVideoProblem.Cause.DMA_UNANSWERED);
        assertThat(problems(rig).get(0).address()).isEqualTo(0xC000);
        assertThat(problems(rig).get(0).isWarning()).isTrue();
    }

    @Test
    void theFirstBlockedAccessIsAWarningShownOnceWithItsAddress() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);
        while (rig.shown().video().mode() != GameBoyVideoMode.DRAWING) {
            rig.edge();
        }

        rig.write(0x8000, 0x05);
        rig.write(0x8001, 0x06);

        assertThat(problems(rig)).extracting(GameBoyVideoProblem::cause)
                .containsExactly(GameBoyVideoProblem.Cause.BLOCKED_ACCESS);
        assertThat(problems(rig).get(0).address()).isEqualTo(0x8000);
        assertThat(rig.shown().video().vram().get(0)).isZero();
    }

    @Test
    void turningTheScreenOffOutsideVerticalBlankWarns() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);
        rig.edges(5);

        rig.write(LCDC, 0x00);

        assertThat(problems(rig)).extracting(GameBoyVideoProblem::cause)
                .containsExactly(GameBoyVideoProblem.Cause.SCREEN_OFF_OUTSIDE_VERTICAL_BLANK);
    }

    @Test
    void rstStartsTheVideoAgainAndForgetsItsWarnings() {
        GameBoyVideoRig rig = new GameBoyVideoRig(null);
        rig.edges(5);
        rig.write(LCDC, 0x00);
        rig.write(SCY, 0x40);

        rig.set("rst", Value.ONE);
        rig.edge();
        rig.set("rst", Value.ZERO);

        assertThat(problems(rig)).isEmpty();
        assertThat(rig.read(SCY)).isEqualTo(Value.of(8, 0));
        assertThat(rig.shown().video().screenOn()).isTrue();
    }

    @Test
    void goingBackToACycleShowsWhatItShowedAndRunsTheSameAgain() {
        GameBoyVideoRig rig = new GameBoyVideoRig("@C000 11 22 33");
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, HISTORY_LIMIT);
        rig.write(0x8000, 0x77);
        rig.edges(300);
        long middle = rig.engine().now();
        VisibleState.GameBoyVideoPartState atMiddle = rig.shown();
        rig.engine().advance(1); // the next input is never at the time of a moment
        rig.write(0x8000, 0x99);
        rig.edges(200);
        VisibleState.GameBoyVideoPartState atEnd = rig.shown();
        long end = rig.engine().now();

        assertThat(rig.engine().goToTime(middle)).isPresent();
        assertThat(rig.shown()).isEqualTo(atMiddle);
        assertThat(rig.shown().video().vram().get(0)).isEqualTo(0x77);
        rig.engine().goToTime(end);

        assertThat(rig.shown()).isEqualTo(atEnd);
    }
}
