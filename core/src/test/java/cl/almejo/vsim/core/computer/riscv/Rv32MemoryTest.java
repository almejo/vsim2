package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A2;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.DATA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Loads, stores and the atomic instructions: lanes, signs, reservations and what is wrong. */
class Rv32MemoryTest {

    private static final int WORD = 0x8091A2F3;
    private static final int OTHER = 0x12345678;

    private static Rv32Bench bench(int... program) {
        Rv32Bench bench = new Rv32Bench().program(program).register(A0, DATA).register(A1, OTHER);
        bench.bus.load(DATA, WORD, 0x7F008000);
        return bench;
    }

    @Test
    void everyLoadTakesItsLanesWithOrWithoutSign() {
        int[] bytes = {0xF3, 0xA2, 0x91, 0x80};
        for (int lane = 0; lane < 4; lane++) {
            assertThat(loaded(Rv32Assembler.lb(A2, lane, A0))).isEqualTo((byte) bytes[lane]);
            assertThat(loaded(Rv32Assembler.lbu(A2, lane, A0))).isEqualTo(bytes[lane]);
        }
        assertThat(loaded(Rv32Assembler.lb(A2, 7, A0))).isEqualTo(0x7F);
        assertThat(loaded(Rv32Assembler.lh(A2, 0, A0))).isEqualTo(0xFFFFA2F3);
        assertThat(loaded(Rv32Assembler.lh(A2, 2, A0))).isEqualTo(0xFFFF8091);
        assertThat(loaded(Rv32Assembler.lh(A2, 6, A0))).isEqualTo(0x7F00);
        assertThat(loaded(Rv32Assembler.lhu(A2, 0, A0))).isEqualTo(0xA2F3);
        assertThat(loaded(Rv32Assembler.lhu(A2, 2, A0))).isEqualTo(0x8091);
        assertThat(loaded(Rv32Assembler.lw(A2, 0, A0))).isEqualTo(WORD);
    }

    private static int loaded(int word) {
        Rv32Bench bench = bench(word);
        assertThat(bench.instruction()).isEqualTo(2);
        return bench.register(A2);
    }

    @Test
    void anOffsetMayBeNegativeAndALoadMayOverwriteItsBase() {
        Rv32Bench bench = bench(Rv32Assembler.lw(A0, -8, A0)).register(A0, DATA + 8);
        bench.instruction();
        assertThat(bench.register(A0)).isEqualTo(WORD);
    }

    @Test
    void everyStoreWritesOnlyItsBytesInTheirLanes() {
        for (int lane = 0; lane < 4; lane++) {
            int bits = 0xFF << lane * 8;
            assertStore(Rv32Assembler.sb(A1, lane, A0), 0x78 << lane * 8, 1 << lane, bits);
        }
        assertStore(Rv32Assembler.sh(A1, 0, A0), 0x5678, 0b0011, 0x0000FFFF);
        assertStore(Rv32Assembler.sh(A1, 2, A0), 0x56780000, 0b1100, 0xFFFF0000);
        assertStore(Rv32Assembler.sw(A1, 0, A0), OTHER, 0b1111, 0xFFFFFFFF);
    }

    private static void assertStore(int word, int value, int mask, int bits) {
        Rv32Bench bench = bench(word).step();
        assertThat(bench.state().access()).isEqualTo(new Rv32Access(DATA, value, mask, Rv32Access.Kind.WRITE));
        assertThat(bench.bus.at(DATA)).isEqualTo(WORD);
        bench.step();
        assertThat(bench.bus.at(DATA)).isEqualTo(WORD & ~bits | value);
        assertThat(bench.state().access())
                .isEqualTo(new Rv32Access(START + 4, 0, Rv32Access.WHOLE_WORD, Rv32Access.Kind.READ));
    }

    @Test
    void aLoadShowsTheWordAndTheBytesItNeeds() {
        assertThat(bench(Rv32Assembler.lbu(A2, 7, A0)).step().state().access())
                .isEqualTo(new Rv32Access(DATA + 4, 0, 0b1000, Rv32Access.Kind.READ));
        assertThat(bench(Rv32Assembler.lh(A2, 2, A0)).step().state().access())
                .isEqualTo(new Rv32Access(DATA, 0, 0b1100, Rv32Access.Kind.READ));
    }

    @Test
    void aMisalignedAccessTrapsWithItsAddressAndNeverReachesTheBus() {
        assertMisaligned(Rv32Assembler.lh(A2, 1, A0), Rv32Cause.MISALIGNED_LOAD, DATA + 1);
        assertMisaligned(Rv32Assembler.lhu(A2, 3, A0), Rv32Cause.MISALIGNED_LOAD, DATA + 3);
        assertMisaligned(Rv32Assembler.lw(A2, 2, A0), Rv32Cause.MISALIGNED_LOAD, DATA + 2);
        assertMisaligned(Rv32Assembler.sh(A1, 1, A0), Rv32Cause.MISALIGNED_STORE, DATA + 1);
        assertMisaligned(Rv32Assembler.sw(A1, 1, A0), Rv32Cause.MISALIGNED_STORE, DATA + 1);
    }

    @Test
    void aMisalignedAtomicTrapsAsItsKind() {
        for (int word : new int[] {Rv32Assembler.sc(A2, A1, A0), Rv32Assembler.amoadd(A2, A1, A0)}) {
            Rv32Bench bench = bench(word).register(A0, DATA + 2);
            bench.instruction();
            bench.assertTrap(Rv32Cause.MISALIGNED_STORE, START, DATA + 2);
        }
        Rv32Bench reserve = bench(Rv32Assembler.lr(A2, A0)).register(A0, DATA + 1);
        reserve.instruction();
        reserve.assertTrap(Rv32Cause.MISALIGNED_LOAD, START, DATA + 1);
    }

    private static void assertMisaligned(int word, int cause, int address) {
        Rv32Bench bench = bench(word);
        assertThat(bench.instruction()).isOne();
        bench.assertTrap(cause, START, address);
        assertThat(bench.bus.accesses()).isOne();
        assertThat(bench.register(A2)).isZero();
    }

    @Test
    void aLoadNeedsOnlyTheBytesItTakes() {
        Rv32Bench good = bench(Rv32Assembler.lbu(A2, 1, A0));
        good.bus.leaveUndefined(DATA, 0b1101);
        good.instruction();
        assertThat(good.register(A2)).isEqualTo(0xA2);
        Rv32Bench bad = bench(Rv32Assembler.lhu(A2, 0, A0));
        bad.bus.leaveUndefined(DATA, 0b0010);
        bad.instruction();
        bad.assertUnansweredRead(Rv32Cause.LOAD_ACCESS_FAULT, START, DATA);
        assertThat(bad.register(A2)).isZero();
    }

    @Test
    void anUnansweredReadIsTheAccessFaultOfItsKindWithThatOption() {
        assertFault(Rv32Assembler.lb(A2, 3, A0), Rv32Cause.LOAD_ACCESS_FAULT, DATA + 3);
        assertFault(Rv32Assembler.lr(A2, A0), Rv32Cause.LOAD_ACCESS_FAULT, DATA);
        assertFault(Rv32Assembler.amoadd(A2, A1, A0), Rv32Cause.STORE_ACCESS_FAULT, DATA);
        Rv32Bench fetch = new Rv32Bench(Rv32Options.UnansweredRead.ACCESS_FAULT);
        fetch.bus.leaveUndefined(START, 0b1000);
        fetch.step().assertTrap(Rv32Cause.FETCH_ACCESS_FAULT, START, START);
    }

    private static void assertFault(int word, int cause, int address) {
        Rv32Bench bench = new Rv32Bench(Rv32Options.UnansweredRead.ACCESS_FAULT).program(word).register(A0, DATA);
        bench.bus.leaveUndefined(DATA, 0b1000);
        bench.instruction();
        bench.assertTrap(cause, START, address);
        assertThat(bench.register(A2)).isZero();
        assertThat(bench.bus.at(DATA)).isZero();
        assertThat(bench.state().progress().reservation()).isEqualTo(Rv32State.NO_RESERVATION);
    }

    @Test
    void anUnansweredFetchStopsAtTheHalfThatFailed() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.pair(Rv32Assembler.C_NOP, Rv32Assembler.NOP));
        bench.bus.leaveUndefined(START + 4, 1);
        bench.steps(2);
        bench.assertUnansweredRead(Rv32Cause.FETCH_ACCESS_FAULT, START + 2, START + 4);
    }

    @Test
    void everyAtomicGivesTheOldWordAndWritesTheNewOne() {
        int[] values = {0, 1, -1, 5, Integer.MAX_VALUE, Integer.MIN_VALUE, WORD, OTHER};
        for (int memory : values) {
            for (int operand : values) {
                assertAtomic(1, memory, operand, operand);
                assertAtomic(0, memory, operand, memory + operand);
                assertAtomic(4, memory, operand, memory ^ operand);
                assertAtomic(12, memory, operand, memory & operand);
                assertAtomic(8, memory, operand, memory | operand);
                assertAtomic(16, memory, operand, Math.min(memory, operand));
                assertAtomic(20, memory, operand, Math.max(memory, operand));
                boolean below = Integer.toUnsignedLong(memory) < Integer.toUnsignedLong(operand);
                assertAtomic(24, memory, operand, below ? memory : operand);
                assertAtomic(28, memory, operand, below ? operand : memory);
            }
        }
    }

    private static void assertAtomic(int function5, int memory, int operand, int expected) {
        for (int order = 0; order < 4; order++) {
            Rv32Bench bench = bench(Rv32Assembler.atomic(function5, order, A1, A1, A0)).register(A1, operand);
            bench.bus.load(DATA, memory);
            assertThat(bench.instruction()).isEqualTo(3);
            assertThat(bench.register(A1)).isEqualTo(memory);
            assertThat(bench.bus.at(DATA)).as("AMO %d of %d and %d", function5, memory, operand)
                    .isEqualTo(expected);
        }
    }

    @Test
    void aStoreConditionalWritesOnceOnlyWhereTheReservationIs() {
        Rv32Bench bench = bench(Rv32Assembler.lr(A2, A0), Rv32Assembler.sc(A2, A1, A0),
                Rv32Assembler.sc(A2, A0, A0));
        assertThat(bench.instruction()).isEqualTo(2);
        assertThat(bench.register(A2)).isEqualTo(WORD);
        assertThat(bench.state().progress().reservation()).isEqualTo(DATA);
        assertThat(bench.instruction()).isEqualTo(2);
        assertThat(bench.register(A2)).isZero();
        assertThat(bench.bus.at(DATA)).isEqualTo(OTHER);
        assertThat(bench.instruction()).isEqualTo(2);
        assertThat(bench.register(A2)).isOne();
        assertThat(bench.bus.at(DATA)).isEqualTo(OTHER);
    }

    @Test
    void aStoreConditionalElsewhereFailsAndEndsTheReservation() {
        Rv32Bench bench = bench(Rv32Assembler.lr(A2, A0), Rv32Assembler.addi(A0, A0, 4),
                Rv32Assembler.sc(A2, A1, A0), Rv32Assembler.addi(A0, A0, -4), Rv32Assembler.sc(A2, A1, A0));
        assertThat(bench.instructions(5)).isEqualTo(List.of(2, 1, 2, 1, 2));
        assertThat(bench.register(A2)).isOne();
        assertThat(bench.bus.at(DATA)).isEqualTo(WORD);
        assertThat(bench.bus.at(DATA + 4)).isEqualTo(0x7F008000);
    }

    @Test
    void aFailedStoreConditionalNeverWritesOnTheBus() {
        Rv32Bench bench = bench(Rv32Assembler.sc(A2, A1, A0)).step();
        assertThat(bench.state().access()).isEqualTo(new Rv32Access(START, 0, 0, Rv32Access.Kind.NONE));
        assertThat(bench.state().stage()).isEqualTo(Rv32State.Stage.STORE);
    }

    @Test
    void theLastWordOfTheMemoryCanBeReserved() {
        Rv32Bench bench = bench(Rv32Assembler.lr(A2, A0), Rv32Assembler.sc(A2, A1, A0)).register(A0, 0xFFFFFFFC);
        bench.instructions(2);
        assertThat(bench.register(A2)).isZero();
        assertThat(bench.bus.at(0xFFFFFFFC)).isEqualTo(OTHER);
    }
}
