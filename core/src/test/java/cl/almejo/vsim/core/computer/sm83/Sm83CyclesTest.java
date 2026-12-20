package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Bench.read;
import static cl.almejo.vsim.core.computer.sm83.Sm83Bench.write;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The machine cycles of every opcode, from the published opcode tables (a conditional one when its condition
 * fails; {@code -} is an opcode that does not exist, {@code P} the CB prefix), and the bus access of each cycle in
 * every kind of instruction.
 */
class Sm83CyclesTest {

    private static final int START = 0xC000;
    private static final String[] CYCLES = {
        "1322112152221121",
        "1322112132221121",
        "2322112122221121",
        "2322333122221121",
        "1111112111111121",
        "1111112111111121",
        "1111112111111121",
        "2222221211111121",
        "1111112111111121",
        "1111112111111121",
        "1111112111111121",
        "1111112111111121",
        "23343424243P3624",
        "233-3424243-3-24",
        "332--424414---24",
        "3321-4243241--24",
    };
    /** The conditional opcodes and the cycles when the condition holds. */
    private static final int[][] TAKEN = {
        {0x20, 3}, {0x28, 3}, {0x30, 3}, {0x38, 3},
        {0xC0, 5}, {0xC8, 5}, {0xD0, 5}, {0xD8, 5},
        {0xC2, 4}, {0xCA, 4}, {0xD2, 4}, {0xDA, 4},
        {0xC4, 6}, {0xCC, 6}, {0xD4, 6}, {0xDC, 6},
    };

    private static int cyclesOf(int opcode, int flags) {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).f(flags).sp(0xD000).hl(0xD100))
                .load(START, opcode, 0x00, 0xC1);
        return bench.instruction();
    }

    private static boolean conditionHolds(int opcode, int flags) {
        int condition = opcode >> 3 & 3;
        int flag = condition < 2 ? Sm83Flags.ZERO : Sm83Flags.CARRY;
        return ((flags & flag) != 0) == ((condition & 1) == 1);
    }

    @Test
    void everyLegalOpcodeTakesTheCyclesOfTheTablesWithTheConditionHoldingOrNot() {
        for (int opcode = 0; opcode < Sm83Bench.OPCODES; opcode++) {
            char expected = CYCLES[opcode >> 4].charAt(opcode & 0x0F);
            assertThat(Sm83Bench.ILLEGAL_OPCODES.contains(opcode)).as("illegal %02X", opcode)
                    .isEqualTo(expected == '-');
            if (expected == '-' || expected == 'P') {
                continue;
            }
            for (int flags : new int[] {0x00, 0xF0}) {
                int cycles = expected - '0';
                for (int[] taken : TAKEN) {
                    if (taken[0] == opcode && conditionHolds(opcode, flags)) {
                        cycles = taken[1];
                    }
                }
                assertThat(cyclesOf(opcode, flags)).as("opcode %02X with flags %02X", opcode, flags)
                        .isEqualTo(cycles);
            }
        }
    }

    @Test
    void theCbInstructionsTakeTwoCyclesThreeToTestABitInMemoryAndFourToChangeIt() {
        for (int opcode = 0; opcode < Sm83Bench.OPCODES; opcode++) {
            Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).hl(0xD100)).load(START, 0xCB, opcode);
            int expected = 2;
            if ((opcode & 7) == 6) {
                expected = opcode >= 0x40 && opcode < 0x80 ? 3 : 4;
            }
            assertThat(bench.instruction()).as("CB %02X", opcode).isEqualTo(expected);
            assertThat(bench.state().instruction()).extracting(Sm83State.Instruction::prefixed,
                    Sm83State.Instruction::opcode,
                    Sm83State.Instruction::cycles).containsExactly(true, opcode, expected);
        }
    }

    private static List<Sm83Access> accessesOf(Sm83StartState start, int... program) {
        Sm83Bench bench = new Sm83Bench().start(start).load(START, program);
        bench.instruction();
        return bench.accesses;
    }

    @Test
    void aCallReadsItsAddressWaitsAndPushesTheReturnAddressHighByteFirst() {
        assertThat(accessesOf(Sm83StartState.at(START).sp(0xD000), 0xCD, 0x34, 0x12)).containsExactly(
                read(START, 0xCD), read(START + 1, 0x34), read(START + 2, 0x12), Sm83Access.none(START + 2),
                write(0xCFFF, 0xC0), write(0xCFFE, 0x03));
    }

    @Test
    void aReturnPopsLowByteFirstAndWaitsOneCycle() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).sp(0xD000)).load(START, 0xC9)
                .load(0xD000, 0x50, 0x01);
        bench.instruction();
        assertThat(bench.accesses).containsExactly(read(START, 0xC9), read(0xD000, 0x50), read(0xD001, 0x01),
                Sm83Access.none(0xD001));
        assertThat(bench.state().registers()).extracting(Sm83State.Registers::pc,
                Sm83State.Registers::sp).containsExactly(0x0150, 0xD002);
    }

    @Test
    void aConditionalReturnSpendsACycleOnTheCondition() {
        assertThat(accessesOf(Sm83StartState.at(START).sp(0xD000).f(Sm83Flags.ZERO), 0xC0))
                .containsExactly(read(START, 0xC0), Sm83Access.none(START));
    }

    @Test
    void pushAndRestartWaitThenWriteHighThenLow() {
        assertThat(accessesOf(Sm83StartState.at(START).sp(0xD000).bc(0xABCD), 0xC5)).containsExactly(
                read(START, 0xC5), Sm83Access.none(START), write(0xCFFF, 0xAB), write(0xCFFE, 0xCD));
        assertThat(accessesOf(Sm83StartState.at(START).sp(0xD000), 0xEF)).containsExactly(
                read(START, 0xEF), Sm83Access.none(START), write(0xCFFF, 0xC0), write(0xCFFE, 0x01));
    }

    @Test
    void storingTheStackPointerWritesItsLowByteThenItsHighByte() {
        assertThat(accessesOf(Sm83StartState.at(START).sp(0xBEEF), 0x08, 0x00, 0xD0)).containsExactly(
                read(START, 0x08), read(START + 1, 0x00), read(START + 2, 0xD0), write(0xD000, 0xEF),
                write(0xD001, 0xBE));
    }

    @Test
    void incrementingMemoryReadsThenWritesTheSameAddress() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).hl(0xD000)).load(START, 0x34)
                .load(0xD000, 0x41);
        bench.instruction();
        assertThat(bench.accesses).containsExactly(read(START, 0x34), read(0xD000, 0x41), write(0xD000, 0x42));
    }

    @Test
    void aCbInstructionOnMemoryFetchesBothBytesThenReadsAndWritesBack() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).hl(0xD000)).load(START, 0xCB, 0x36)
                .load(0xD000, 0x12);
        bench.instruction();
        assertThat(bench.accesses).containsExactly(read(START, 0xCB), read(START + 1, 0x36), read(0xD000, 0x12),
                write(0xD000, 0x21));
    }

    @Test
    void jumpsWaitOneCycleAfterReadingWhereTo() {
        assertThat(accessesOf(Sm83StartState.at(START), 0x18, 0x10)).containsExactly(read(START, 0x18),
                read(START + 1, 0x10), Sm83Access.none(START + 1));
        assertThat(accessesOf(Sm83StartState.at(START), 0xC3, 0x00, 0x01)).containsExactly(read(START, 0xC3),
                read(START + 1, 0x00), read(START + 2, 0x01), Sm83Access.none(START + 2));
    }

    @Test
    void eachCycleDoesAtMostOneAccessOnTheBus() {
        for (int opcode = 0; opcode < Sm83Bench.OPCODES; opcode++) {
            if (Sm83Bench.ILLEGAL_OPCODES.contains(opcode)) {
                continue;
            }
            Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).sp(0xD000).hl(0xD100))
                    .load(START, opcode, 0x00, 0xC1);
            int cycles = bench.instruction();
            assertThat(bench.bus.reads() + bench.bus.writes()).as("opcode %02X", opcode).isLessThanOrEqualTo(cycles);
            long busyCycles = bench.accesses.stream().filter(access -> access.kind() != Sm83Access.Kind.NONE).count();
            assertThat(busyCycles).isEqualTo(bench.bus.reads() + bench.bus.writes());
        }
    }
}
