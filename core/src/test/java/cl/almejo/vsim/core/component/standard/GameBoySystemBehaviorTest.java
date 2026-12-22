package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The «Sistema Game Boy» on a bus: who answers DI, which edge takes a write, the interrupt pins and the BIOS pin. */
class GameBoySystemBehaviorTest {

    private static final int JOYPAD = 0xFF00;
    private static final int DIV = 0xFF04;
    private static final int TIMA = 0xFF05;
    private static final int TMA = 0xFF06;
    private static final int FLAGS = 0xFF0F;
    private static final int BIOS_OFF = 0xFF50;
    private static final long LIMIT = 64L * 1024 * 1024;

    @Test
    void diIsZOffItsAddressesAndWhenNothingReads() {
        GameBoySystemRig rig = new GameBoySystemRig(true);

        rig.set("A", DIV);
        assertThat(rig.net("DI")).as("RD = 0").isEqualTo(Value.highImpedance(8));
        for (int address : new int[]{0x0000, 0x1234, 0x8000, 0xFE00, 0xFF01, 0xFF03, 0xFF08, 0xFF0E, 0xFF10, 0xFF40,
                0xFF4F, 0xFF51, 0xFF80, 0xFFFF}) {
            rig.present(address);
            assertThat(rig.net("DI")).as("address %04X", address).isEqualTo(Value.highImpedance(8));
        }
    }

    @Test
    void diAnswersTheRegistersOnARead() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.write(TMA, 0x5A);
        rig.write(FLAGS, 0x02);

        rig.present(TMA);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0x5A));
        rig.present(FLAGS);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0xE2));
        rig.set("RD", 0);
        assertThat(rig.net("DI")).isEqualTo(Value.highImpedance(8));
    }

    @Test
    void aReadShowsTheStateBeforeTheEdgeAndTheNextOneAfterIt() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.present(DIV);
        rig.edges(63);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0));

        rig.engine().setInput("CLK", Value.ONE);
        rig.engine().advance(0);
        assertThat(rig.net("DI")).as("not at the 64th edge's own unit").isEqualTo(Value.of(8, 0));
        rig.engine().advance(50);
        rig.engine().setInput("CLK", Value.ZERO);
        rig.engine().advance(50);

        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 1));
    }

    @Test
    void aWriteIsTakenAtTheRisingEdgeOnlyWithWrUp() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.set("A", TMA);
        rig.set("DO", 0x55);
        rig.edge();
        assertThat(rig.shown().registers().tma()).as("WR = 0").isZero();

        rig.set("WR", 1);
        assertThat(rig.shown().registers().tma()).as("before the edge").isZero();
        rig.engine().setInput("CLK", Value.ONE);
        rig.engine().advance(50);
        assertThat(rig.shown().registers().tma()).as("at the rising edge").isEqualTo(0x55);
        rig.set("DO", 0x66);
        rig.engine().setInput("CLK", Value.ZERO);
        rig.engine().advance(50);
        assertThat(rig.shown().registers().tma()).as("the falling edge does nothing").isEqualTo(0x55);
    }

    @Test
    void aWriteOutsideItsAddressesChangesNothing() {
        GameBoySystemRig rig = new GameBoySystemRig(true);

        rig.write(0xC005, 0x77);
        rig.write(0xFF08, 0x77);

        VisibleState.GameBoySystemState shown = rig.shown();
        assertThat(shown.registers().tima()).isZero();
        assertThat(shown.registers().tma()).isZero();
        assertThat(shown.registers().lastAccess().kind()).isEqualTo(
                cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Kind.NONE);
    }

    @Test
    void anInterruptPulseOnIntSetsItsFlagAtTheNextEdgeAndIrqShowsIt() {
        GameBoySystemRig rig = new GameBoySystemRig(true);

        rig.engine().setInput("INT", Value.of(2, 1));
        rig.engine().advance(5);
        rig.engine().setInput("INT", Value.of(2, 0));
        rig.engine().advance(50);
        assertThat(rig.net("IRQ")).as("before the edge").isEqualTo(Value.of(5, 0));
        rig.edge();

        assertThat(rig.net("IRQ")).isEqualTo(Value.of(5, 1));
        rig.set("INT", 2);
        rig.edge();
        assertThat(rig.net("IRQ")).isEqualTo(Value.of(5, 3));
    }

    @Test
    void aLevelHeldOnIntSetsTheFlagOnlyOnceAndIackClearsIt() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.set("INT", 1);
        rig.edge();
        rig.set("IACK", 1);
        rig.edge();
        assertThat(rig.net("IRQ")).as("cleared while INT stays up").isEqualTo(Value.of(5, 0));
        rig.set("IACK", 0);
        rig.edges(3);

        assertThat(rig.net("IRQ")).isEqualTo(Value.of(5, 0));
        assertThat(rig.shown().registers().lastAcknowledged()).isZero();
    }

    @Test
    void theTimerOverflowRaisesIrqBitTwo() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.write(TIMA, 0xFF);
        rig.write(0xFF07, 0x05);

        rig.edges(8);

        assertThat(rig.net("IRQ")).isEqualTo(Value.of(5, 4));
    }

    @Test
    void theJoypadReadsTheGamepadsBusInvertedAndRaisesItsInterrupt() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.write(JOYPAD, 0x10);
        rig.present(JOYPAD);
        assertThat(rig.net("DI")).isEqualTo(Value.of(8, 0xDF));

        rig.set("BOT", 0x10);
        assertThat(rig.net("DI")).as("A held, seen at once").isEqualTo(Value.of(8, 0xDE));
        rig.edge();

        assertThat(rig.net("IRQ")).isEqualTo(Value.of(5, 0x10));
        assertThat(rig.shown().buttons()).isEqualTo(0x10);
    }

    @Test
    void theBiosPinFollowsBootAtResetAndFf50() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        assertThat(rig.net("BIOS")).as("BOOT = 0").isEqualTo(Value.ZERO);

        rig.set("BOOT", 1);
        rig.set("RST", 1);
        rig.edge();
        rig.set("RST", 0);
        assertThat(rig.net("BIOS")).isEqualTo(Value.ONE);
        rig.write(BIOS_OFF, 0);
        assertThat(rig.net("BIOS")).isEqualTo(Value.ZERO);
        rig.edges(3);
        assertThat(rig.net("BIOS")).isEqualTo(Value.ZERO);
    }

    @Test
    void anUnconnectedBootCountsAsZero() {
        GameBoySystemRig rig = new GameBoySystemRig(false);

        rig.set("RST", 1);
        rig.edge();

        assertThat(rig.net("BIOS")).isEqualTo(Value.ZERO);
    }

    @Test
    void theBiosIsOnFromPowerOnWhenBootIsAlreadyUp() {
        GameBoySystemRig rig = new GameBoySystemRig(true);

        rig.set("BOOT", 1);

        assertThat(rig.net("BIOS")).as("no edge yet: BOOT is still being read").isEqualTo(Value.ONE);
        rig.edge();
        rig.set("BOOT", 0);
        assertThat(rig.net("BIOS")).as("after an edge it only changes at RST").isEqualTo(Value.ONE);
    }

    @Test
    void resetRestartsEverythingAtTheEdge() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.write(TMA, 0x42);
        rig.write(FLAGS, 0x07);
        rig.edges(70);

        rig.set("RST", 1);
        assertThat(rig.shown().registers().tma()).as("not before the edge").isEqualTo(0x42);
        rig.edge();

        assertThat(rig.shown().registers().tma()).isZero();
        assertThat(rig.shown().registers().div()).isZero();
        assertThat(rig.net("IRQ")).isEqualTo(Value.of(5, 0));
    }

    @Test
    void theDivPinIsDivBitFour() {
        GameBoySystemRig rig = new GameBoySystemRig(true);

        rig.edges(1023);
        assertThat(rig.net("DIV")).isEqualTo(Value.ZERO);
        rig.edges(1);
        assertThat(rig.net("DIV")).isEqualTo(Value.ONE);
        rig.edges(2048);
        assertThat(rig.net("DIV")).isEqualTo(Value.ONE);
        rig.edges(0);
    }

    @Test
    void goingBackToEachCycleShowsWhatItShowed() {
        GameBoySystemRig rig = new GameBoySystemRig(true);
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, LIMIT);
        List<Long> times = new ArrayList<>();
        List<List<Object>> moments = new ArrayList<>();
        moments.add(momentOf(rig));
        times.add(rig.engine().now());
        int[][] script = {{TMA, 0xFD}, {TIMA, 0xFE}, {0xFF07, 0x05}, {JOYPAD, 0x10}, {FLAGS, 0x00}, {BIOS_OFF, 1}};
        for (int index = 0; index < 24; index++) {
            rig.engine().advance(1); // the next input is never at the time of a moment
            if (index < script.length) {
                rig.write(script[index][0], script[index][1]);
            } else {
                rig.edge();
            }
            moments.add(momentOf(rig));
            times.add(rig.engine().now());
        }

        for (int index = moments.size() - 1; index >= 0; index--) {
            assertThat(rig.engine().goToTime(times.get(index))).isPresent();
            assertThat(momentOf(rig)).as("moment %d", index).isEqualTo(moments.get(index));
        }
    }

    private static List<Object> momentOf(GameBoySystemRig rig) {
        return List.of(rig.shown(), rig.net("DI"), rig.net("IRQ"), rig.net("DIV"), rig.net("BIOS"));
    }
}
