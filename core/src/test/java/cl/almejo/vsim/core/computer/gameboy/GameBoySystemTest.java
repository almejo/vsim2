package cl.almejo.vsim.core.computer.gameboy;

import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Access;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Cycle;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Kind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The timer, the interrupt flags, the joypad and FF50 of the Game Boy's system, one machine cycle at a time. */
class GameBoySystemTest {

    private static final int JOYPAD = 0xFF00;
    private static final int DIV = 0xFF04;
    private static final int TIMA = 0xFF05;
    private static final int TMA = 0xFF06;
    private static final int TAC = 0xFF07;
    private static final int FLAGS = 0xFF0F;
    private static final int BIOS_OFF = 0xFF50;
    private static final int TIMER_FLAG = 0x04;
    private static final int RIGHT = 0x01;
    private static final int UP = 0x04;
    private static final int BUTTON_A = 0x10;
    private static final int START = 0x80;

    private final GameBoySystem system = new GameBoySystem();

    private static Cycle idle() {
        return new Cycle(0, 0, false, false, 0, 0);
    }

    private static Cycle write(int address, int value) {
        return new Cycle(address, value, false, true, 0, 0);
    }

    private void cycles(int count) {
        for (int index = 0; index < count; index++) {
            system.step(idle());
        }
    }

    private void write(int address, int value, int buttons) {
        system.step(new Cycle(address, value, false, true, 0, buttons));
    }

    private int joypad(int buttons) {
        return system.read(JOYPAD, buttons);
    }

    @Test
    void divCountsOneEverySixtyFourCyclesAndAWriteClearsIt() {
        system.reset(false);

        cycles(63);
        assertThat(system.div()).isZero();
        cycles(1);
        assertThat(system.div()).isEqualTo(1);
        cycles(64 * 5);
        assertThat(system.div()).isEqualTo(6);

        system.step(write(DIV, 0x99));
        assertThat(system.div()).isZero();
        assertThat(system.read(DIV, 0)).isZero();
    }

    @Test
    void theDivTickIsBitFourOfDivAndFallsEvery2048Cycles() {
        system.reset(false);

        List<Integer> fallsAt = new ArrayList<>();
        int previous = system.divTick();
        for (int cycle = 1; cycle <= 4096; cycle++) {
            system.step(idle());
            if (previous == 1 && system.divTick() == 0) {
                fallsAt.add(cycle);
            }
            previous = system.divTick();
            assertThat(system.divTick()).isEqualTo(system.div() >> 4 & 1);
        }

        assertThat(fallsAt).containsExactly(2048, 4096);
    }

    @Test
    void timaCountsAtTheRateOfTac() {
        int[] periods = {256, 4, 16, 64};
        for (int rate = 0; rate < periods.length; rate++) {
            assertThat(GameBoySystem.cyclesPerCount(4 | rate)).isEqualTo(periods[rate]);
            system.reset(false);
            system.step(write(DIV, 0));
            system.step(write(TAC, 4 | rate));
            List<Integer> increments = new ArrayList<>();
            int previous = system.tima();
            for (int cycle = 1; cycle <= periods[rate] * 3; cycle++) {
                system.step(idle());
                if (system.tima() != previous) {
                    increments.add(cycle);
                    previous = system.tima();
                }
            }
            assertThat(increments).as("rate %d", rate).hasSize(3);
            assertThat(increments.get(1) - increments.get(0)).as("rate %d", rate).isEqualTo(periods[rate]);
            assertThat(increments.get(2) - increments.get(1)).as("rate %d", rate).isEqualTo(periods[rate]);
        }
    }

    @Test
    void timaStandsStillWithTheTimerOff() {
        system.reset(false);
        system.step(write(TAC, 0x01));

        cycles(600);

        assertThat(system.tima()).isZero();
        assertThat(system.read(TAC, 0)).isEqualTo(0xF9);
    }

    @Test
    void timaReadsZeroForOneCycleBeforeTmaIsLoadedAndTheTimerFlagRises() {
        system.reset(false);
        system.step(write(TMA, 0xC0));
        system.step(write(TIMA, 0xFF));
        system.step(write(TAC, 0x05));
        cyclesUntil(() -> system.tima() == 0);

        assertThat(system.tima()).isZero();
        assertThat(system.interruptFlags() & TIMER_FLAG).isZero();
        system.step(idle());
        assertThat(system.tima()).isEqualTo(0xC0);
        assertThat(system.interruptFlags() & TIMER_FLAG).isEqualTo(TIMER_FLAG);
    }

    @Test
    void aTmaWriteInTheReloadCycleSendsTheOldValue() {
        system.reset(false);
        system.step(write(TMA, 0xC0));
        system.step(write(TIMA, 0xFF));
        system.step(write(TAC, 0x05));
        cyclesUntil(() -> system.tima() == 0);

        system.step(write(TMA, 0x33));

        assertThat(system.tima()).isEqualTo(0xC0);
        assertThat(system.read(TMA, 0)).isEqualTo(0x33);
    }

    @Test
    void aTimaWriteInTheCycleItReadsZeroKeepsItAndCancelsTheInterrupt() {
        system.reset(false);
        system.step(write(TMA, 0xC0));
        system.step(write(TIMA, 0xFF));
        system.step(write(TAC, 0x05));
        cyclesUntil(() -> system.tima() == 0);

        system.step(write(TIMA, 0x12));

        assertThat(system.tima()).isEqualTo(0x12);
        assertThat(system.interruptFlags() & TIMER_FLAG).isZero();
    }

    private void cyclesUntil(java.util.function.BooleanSupplier condition) {
        int guard = 0;
        while (!condition.getAsBoolean() && guard++ < 10_000) {
            system.step(idle());
        }
    }

    @Test
    void theJoypadSelectsTheButtonsOrTheDirectionsAndReadsZeroWhenPressed() {
        system.reset(false);

        assertThat(joypad(BUTTON_A | RIGHT)).as("nothing selected").isEqualTo(0xFF);
        write(JOYPAD, 0x10, 0);
        assertThat(joypad(0)).as("buttons, none held").isEqualTo(0xDF);
        assertThat(joypad(BUTTON_A)).as("A").isEqualTo(0xDE);
        assertThat(joypad(RIGHT)).as("right is not in the buttons").isEqualTo(0xDF);
        assertThat(joypad(START)).as("start").isEqualTo(0xD7);
        write(JOYPAD, 0x20, 0);
        assertThat(joypad(RIGHT | UP)).as("directions").isEqualTo(0xEA);
        assertThat(joypad(BUTTON_A)).as("A is not in the directions").isEqualTo(0xEF);
        write(JOYPAD, 0x00, 0);
        assertThat(joypad(BUTTON_A | RIGHT)).as("both groups share the line").isEqualTo(0xCE);
    }

    @Test
    void onlyBitsFiveAndFourOfJoypadAreWritable() {
        system.reset(false);

        system.step(write(JOYPAD, 0x00));
        assertThat(joypad(0)).as("bits 7-6 read 1, the low nibble is not stored").isEqualTo(0xCF);

        system.step(write(JOYPAD, 0xC0 | 0x20 | 0x0A));
        assertThat(joypad(0)).isEqualTo(0xEF);
    }

    @Test
    void theJoypadInterruptRisesWhenTheFirstSelectedButtonIsPressed() {
        system.reset(false);
        write(JOYPAD, 0x10, 0);

        system.step(new Cycle(0, 0, false, false, 0, RIGHT));
        assertThat(system.interruptFlags()).as("right is not selected").isZero();
        system.step(new Cycle(0, 0, false, false, 0, BUTTON_A));
        assertThat(system.interruptFlags()).isEqualTo(0x10);
    }

    @Test
    void aSecondButtonWhileOneIsHeldDoesNotRaiseItAgain() {
        system.reset(false);
        write(JOYPAD, 0x10, 0);
        system.step(new Cycle(0, 0, false, false, 0, BUTTON_A));
        system.step(new Cycle(0, 0, false, true, 0x10, BUTTON_A));
        assertThat(system.interruptFlags()).as("acknowledged").isZero();

        system.step(new Cycle(0, 0, false, false, 0, BUTTON_A | START));
        assertThat(system.interruptFlags()).isZero();
        system.step(new Cycle(0, 0, false, false, 0, 0));
        system.step(new Cycle(0, 0, false, false, 0, START));
        assertThat(system.interruptFlags()).as("pressed again after all were released").isEqualTo(0x10);
    }

    @Test
    void requestsSetTheirFlagsAndSerialIsNeverSet() {
        system.reset(false);

        system.requestInterrupts(0x03);
        assertThat(system.interruptFlags()).as("not before the edge").isZero();
        cycles(1);

        assertThat(system.interruptFlags()).isEqualTo(0x03);
        assertThat(system.read(FLAGS, 0)).as("bits 7-5 read 1").isEqualTo(0xE3);
    }

    @Test
    void anAcknowledgeClearsOnlyThatFlagAndAWriteReplacesThemAll() {
        system.reset(false);
        system.requestInterrupts(0x03);
        cycles(1);

        system.step(new Cycle(0, 0, false, false, 0x01, 0));
        assertThat(system.interruptFlags()).isEqualTo(0x02);
        assertThat(system.lastAcknowledged()).isZero();
        system.requestInterrupts(0x11);
        cycles(1);
        system.step(write(FLAGS, 0xE4));

        assertThat(system.interruptFlags()).isEqualTo(0x04);
    }

    @Test
    void aRequestAtTheEdgeOfItsAcknowledgeWins() {
        system.reset(false);
        system.requestInterrupts(0x01);
        cycles(1);

        system.requestInterrupts(0x01);
        system.step(new Cycle(0, 0, false, false, 0x01, 0));

        assertThat(system.interruptFlags()).isEqualTo(0x01);
    }

    @Test
    void theBiosStartsOnOnlyWithBootAndAnyWriteToFf50TurnsItOffUntilReset() {
        system.reset(false);
        assertThat(system.biosOn()).isFalse();
        assertThat(system.read(BIOS_OFF, 0)).isEqualTo(0xFF);

        system.reset(true);
        assertThat(system.biosOn()).isTrue();
        assertThat(system.read(BIOS_OFF, 0)).isEqualTo(0xFE);
        system.step(write(BIOS_OFF, 0x00));
        assertThat(system.biosOn()).isFalse();
        system.step(write(BIOS_OFF, 0x00));
        assertThat(system.biosOn()).isFalse();
        system.reset(true);
        assertThat(system.biosOn()).isTrue();
    }

    @Test
    void onlyItsOwnAddressesAreAnswered() {
        List<Integer> answered = new ArrayList<>();
        for (int address = 0; address <= 0xFFFF; address++) {
            if (GameBoySystem.answers(address)) {
                answered.add(address);
            }
        }

        assertThat(answered).containsExactly(0xFF00, 0xFF04, 0xFF05, 0xFF06, 0xFF07, 0xFF0F, 0xFF50);
    }

    @Test
    void theLastAccessIsWhatTheSystemReadOrWrote() {
        system.reset(false);
        system.step(write(TMA, 0x5A));
        assertThat(system.lastAccess()).isEqualTo(new Access(Kind.WRITE, TMA, 0x5A));

        system.step(new Cycle(TMA, 0, true, false, 0, 0));
        assertThat(system.lastAccess()).isEqualTo(new Access(Kind.READ, TMA, 0x5A));

        system.step(new Cycle(0xC000, 0, true, false, 0, 0));
        assertThat(system.lastAccess()).as("not its own address: unchanged").isEqualTo(
                new Access(Kind.READ, TMA, 0x5A));
    }

    @Test
    void savingAndRestoringAtEveryCycleGoesOnTheSame() {
        List<Cycle> script = script();
        system.reset(true);
        List<GameBoySystem.State> states = new ArrayList<>();
        List<List<Integer>> traces = new ArrayList<>();
        for (Cycle cycle : script) {
            states.add(system.state());
            traces.add(trace(system));
            system.requestInterrupts(cycle.address() == TMA ? 0x02 : 0);
            system.step(cycle);
        }
        List<Integer> end = trace(system);

        for (int index = 0; index < script.size(); index++) {
            GameBoySystem again = new GameBoySystem();
            again.restore(states.get(index));
            assertThat(trace(again)).as("restored at %d", index).isEqualTo(traces.get(index));
            for (int next = index; next < script.size(); next++) {
                again.requestInterrupts(script.get(next).address() == TMA ? 0x02 : 0);
                again.step(script.get(next));
            }
            assertThat(trace(again)).as("run from %d", index).isEqualTo(end);
        }
    }

    private static List<Cycle> script() {
        List<Cycle> script = new ArrayList<>();
        script.add(write(TMA, 0xF0));
        script.add(write(TIMA, 0xFE));
        script.add(write(TAC, 0x05));
        script.add(write(JOYPAD, 0x10));
        for (int index = 0; index < 40; index++) {
            script.add(new Cycle(index % 7 == 0 ? TIMA : 0, 0, true, false, index == 30 ? 0x04 : 0,
                    index > 20 && index < 28 ? BUTTON_A : 0));
        }
        script.add(write(BIOS_OFF, 1));
        script.add(write(DIV, 1));
        return script;
    }

    private static List<Integer> trace(GameBoySystem target) {
        return List.of(target.div(), target.tima(), target.tma(), target.tac(), target.interruptFlags(),
                target.biosOn() ? 1 : 0, target.divTick(), target.read(JOYPAD, BUTTON_A), target.lastAcknowledged(),
                target.lastAccess().address());
    }
}
