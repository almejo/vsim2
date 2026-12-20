package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Bench.read;
import static cl.almejo.vsim.core.computer.sm83.Sm83Bench.write;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Interrupts, EI and DI, HALT with its bug, and STOP. */
class Sm83InterruptsTest {

    private static final int START = 0xC000;
    private static final int NOP = 0x00;
    private static final int HALT = 0x76;
    private static final int EI = 0xFB;
    private static final int RST_08 = 0xCF;
    private static final int DI = 0xF3;
    private static final int STOP = 0x10;
    private static final int INCREMENT_A = 0x3C;

    private static Sm83Bench bench(boolean interruptsEnabled, int... program) {
        return new Sm83Bench().start(Sm83StartState.at(START).sp(0xD000).ime(interruptsEnabled)).load(START, program);
    }

    @Test
    void anInterruptTakesFiveCyclesPushesThePcAndJumpsToItsVector() {
        Sm83Bench bench = bench(true, NOP);
        bench.interruptsRequested = 0b00100;
        assertThat(bench.instruction()).isEqualTo(5);
        assertThat(bench.state()).extracting(Sm83State::pc, Sm83State::sp, Sm83State::ime)
                .containsExactly(0x50, 0xCFFE, false);
        assertThat(bench.accesses).containsExactly(Sm83Access.none(START), Sm83Access.none(START),
                write(0xCFFF, 0xC0), write(0xCFFE, 0x00), Sm83Access.none(0xCFFE));
        assertThat(bench.interruptsTaken).containsExactly(0b00100, 0, 0, 0, 0);
    }

    @Test
    void theLowestBitGoesFirstAndEachHasItsVector() {
        int[] vectors = {0x40, 0x48, 0x50, 0x58, 0x60};
        for (int bit = 0; bit < 5; bit++) {
            Sm83Bench bench = bench(true, NOP);
            bench.interruptsRequested = 0b11111 & -(1 << bit);
            bench.instruction();
            assertThat(bench.state().pc()).as("bit %d", bit).isEqualTo(vectors[bit]);
            assertThat(bench.interruptsTaken.getFirst()).isEqualTo(1 << bit);
        }
    }

    @Test
    void onlyTheFiveInterruptLinesCount() {
        Sm83Bench bench = bench(true, INCREMENT_A);
        bench.interruptsRequested = 0b1110_0000;
        assertThat(bench.instruction()).isOne();
        assertThat(bench.state().a()).isEqualTo(1);
    }

    @Test
    void withInterruptsDisabledARequestIsIgnored() {
        Sm83Bench bench = bench(false, INCREMENT_A);
        bench.interruptsRequested = 1;
        assertThat(bench.instruction()).isOne();
        assertThat(bench.state()).extracting(Sm83State::a, Sm83State::pc).containsExactly(1, START + 1);
    }

    @Test
    void eiEnablesInterruptsOnlyAfterTheNextInstruction() {
        Sm83Bench bench = bench(false, EI, INCREMENT_A, INCREMENT_A);
        bench.interruptsRequested = 1;
        bench.instruction();
        assertThat(bench.state().ime()).isFalse();
        bench.instruction();
        assertThat(bench.state()).extracting(Sm83State::a, Sm83State::ime).containsExactly(1, true);
        bench.instruction();
        assertThat(bench.state()).extracting(Sm83State::a, Sm83State::pc).containsExactly(1, 0x40);
    }

    @Test
    void diRightAfterEiKeepsInterruptsOff() {
        Sm83Bench bench = bench(false, EI, DI, INCREMENT_A);
        bench.interruptsRequested = 1;
        bench.instructions(3);
        assertThat(bench.state()).extracting(Sm83State::a, Sm83State::ime).containsExactly(1, false);
    }

    @Test
    void retiReturnsAndEnablesInterruptsAtOnce() {
        Sm83Bench bench = bench(false, 0xD9).load(0xD000, 0x34, 0x12);
        bench.instruction();
        assertThat(bench.state()).extracting(Sm83State::pc, Sm83State::ime).containsExactly(0x1234, true);
    }

    @Test
    void haltWaitsWithoutTouchingTheBusUntilARequestAndThenServesIt() {
        Sm83Bench bench = bench(true, HALT, INCREMENT_A);
        bench.instruction();
        assertThat(bench.state().mode()).isEqualTo(Sm83State.Mode.HALTED);
        for (int index = 0; index < 5; index++) {
            bench.cycle();
        }
        assertThat(bench.accesses.subList(1, 6)).allMatch(access -> access.kind() == Sm83Access.Kind.NONE);
        assertThat(bench.state().pc()).isEqualTo(START + 1);
        bench.interruptsRequested = 0b10;
        bench.cycle();
        assertThat(bench.state().mode()).isEqualTo(Sm83State.Mode.RUNNING);
        bench.instruction();
        assertThat(bench.state().pc()).isEqualTo(0x48);
        assertThat(new int[] {bench.bus.at(0xCFFF), bench.bus.at(0xCFFE)}).containsExactly(0xC0, 0x01);
    }

    @Test
    void haltWithInterruptsDisabledWakesAndGoesOnWithoutServing() {
        Sm83Bench bench = bench(false, HALT, INCREMENT_A);
        bench.instruction();
        bench.cycle();
        bench.interruptsRequested = 1;
        bench.cycle();
        bench.instruction();
        assertThat(bench.state()).extracting(Sm83State::a, Sm83State::pc, Sm83State::mode)
                .containsExactly(1, START + 2, Sm83State.Mode.RUNNING);
    }

    @Test
    void haltWithARequestAndInterruptsDisabledReadsTheNextOpcodeTwice() {
        Sm83Bench bench = bench(false, HALT, INCREMENT_A, NOP);
        bench.interruptsRequested = 1;
        bench.instruction();
        assertThat(bench.state().mode()).isEqualTo(Sm83State.Mode.RUNNING);
        bench.instructions(2);
        assertThat(bench.state()).extracting(Sm83State::a, Sm83State::pc).containsExactly(2, START + 2);
        assertThat(bench.accesses).containsExactly(read(START, HALT), read(START + 1, INCREMENT_A),
                read(START + 1, INCREMENT_A));
    }

    @Test
    void eiThenHaltWithARequestServesItAtOnceAndReturnsToTheHalt() {
        Sm83Bench bench = bench(false, EI, HALT, INCREMENT_A);
        bench.interruptsRequested = 1;
        bench.instructions(2);
        assertThat(bench.state()).extracting(Sm83State::mode, Sm83State::ime)
                .containsExactly(Sm83State.Mode.RUNNING, true);
        bench.instruction();
        assertThat(bench.state().pc()).isEqualTo(0x40);
        assertThat(new int[] {bench.bus.at(0xCFFF), bench.bus.at(0xCFFE)}).containsExactly(0xC0, 0x01);
    }

    @Test
    void eiThenHaltThenRstWithARequestStillReturnsToTheHalt() {
        Sm83Bench bench = bench(false, EI, HALT, RST_08);
        bench.interruptsRequested = 1;
        bench.instructions(3);
        assertThat(bench.state().pc()).isEqualTo(0x40);
        assertThat(new int[] {bench.bus.at(0xCFFF), bench.bus.at(0xCFFE)}).containsExactly(0xC0, 0x01);
    }

    @Test
    void stopWaitsForTheButtonsInterruptAndNothingElse() {
        Sm83Bench bench = bench(false, STOP, INCREMENT_A);
        bench.instruction();
        assertThat(bench.state()).extracting(Sm83State::mode, Sm83State::pc)
                .containsExactly(Sm83State.Mode.STOPPED, START + 1);
        bench.interruptsRequested = 0b01111;
        bench.cycle();
        bench.cycle();
        assertThat(bench.state().mode()).isEqualTo(Sm83State.Mode.STOPPED);
        bench.interruptsRequested = 0b10000;
        bench.cycle();
        assertThat(bench.state().mode()).isEqualTo(Sm83State.Mode.RUNNING);
        bench.instruction();
        assertThat(bench.state().a()).isEqualTo(1);
    }

    @Test
    void aResetLeavesStop() {
        Sm83Bench bench = bench(false, STOP);
        bench.instruction();
        bench.core.reset();
        assertThat(bench.state()).extracting(Sm83State::mode, Sm83State::pc).containsExactly(Sm83State.Mode.RUNNING, 0);
    }

    @Test
    void theStateShowsTheInterruptBeingServed() {
        Sm83Bench bench = bench(true, NOP);
        bench.interruptsRequested = 0b01000;
        bench.cycle();
        assertThat(bench.state()).extracting(Sm83State::servedInterrupt, Sm83State::cycleInInstruction,
                Sm83State::cyclesOfInstruction).containsExactly(0b01000, 1, 5);
    }
}
