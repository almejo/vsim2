package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_C;
import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_H;
import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_N;
import static cl.almejo.vsim.core.computer.sm83.Sm83StartState.FLAG_Z;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Every result and flag of the arithmetic over all its inputs, against references written another way: the
 * additions and subtractions bit by bit as a ripple-carry adder, DAA by its decimal rule. The instructions run on the
 * core, so the decoding of each family is checked too.
 */
class Sm83ArithmeticTest {

    private static final int START = 0xC000;
    private static final int OPCODE_ADD_B = 0x80;
    private static final int OPCODE_ADC_B = 0x88;
    private static final int OPCODE_SUB_B = 0x90;
    private static final int OPCODE_SBC_B = 0x98;
    private static final int OPCODE_AND_B = 0xA0;
    private static final int OPCODE_XOR_B = 0xA8;
    private static final int OPCODE_OR_B = 0xB0;
    private static final int OPCODE_CP_B = 0xB8;
    private static final int OPCODE_DAA = 0x27;
    private static final int PREFIX = 0xCB;

    /** The bit-by-bit sum: {@code [result, carry out of bit 3, carry out of bit 7]}. */
    private static int[] rippleAdd(int first, int second, int carryIn) {
        int carry = carryIn;
        int result = 0;
        int halfCarry = 0;
        for (int bit = 0; bit < 8; bit++) {
            int firstBit = first >> bit & 1;
            int secondBit = second >> bit & 1;
            result |= (firstBit ^ secondBit ^ carry) << bit;
            carry = firstBit & secondBit | carry & (firstBit ^ secondBit);
            if (bit == 3) {
                halfCarry = carry;
            }
        }
        return new int[] {result, halfCarry, carry};
    }

    private static int flags(boolean zero, boolean subtract, boolean halfCarry, boolean carry) {
        return (zero ? FLAG_Z : 0) | (subtract ? FLAG_N : 0) | (halfCarry ? FLAG_H : 0) | (carry ? FLAG_C : 0);
    }

    private static Sm83State run(int accumulator, int flagsBefore, int operandInB, int... program) {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).a(accumulator).f(flagsBefore)
                .bc(operandInB << 8).hl(0xD000)).load(START, program);
        bench.instruction();
        return bench.state();
    }

    @Test
    void addAndAddWithCarryMatchARippleCarryAdderOverEveryInput() {
        int allFlags = FLAG_Z | FLAG_N | FLAG_H | FLAG_C;
        for (int accumulator = 0; accumulator < 256; accumulator++) {
            for (int operand = 0; operand < 256; operand++) {
                assertSum(accumulator, operand, 0, run(accumulator, allFlags, operand, OPCODE_ADD_B));
                assertSum(accumulator, operand, 0, run(accumulator, FLAG_Z | FLAG_N, operand, OPCODE_ADC_B));
                assertSum(accumulator, operand, 1, run(accumulator, FLAG_C, operand, OPCODE_ADC_B));
            }
        }
    }

    private static void assertSum(int accumulator, int operand, int carryIn, Sm83State after) {
        int[] sum = rippleAdd(accumulator, operand, carryIn);
        assertThat(new int[] {after.a(), after.f()})
                .as("%02X + %02X + %d", accumulator, operand, carryIn)
                .containsExactly(sum[0], flags(sum[0] == 0, false, sum[1] == 1, sum[2] == 1));
    }

    @Test
    void subtractSubtractWithCarryAndCompareMatchTheAdderOfTheComplement() {
        for (int accumulator = 0; accumulator < 256; accumulator++) {
            for (int operand = 0; operand < 256; operand++) {
                for (int borrowIn = 0; borrowIn < 2; borrowIn++) {
                    int[] sum = rippleAdd(accumulator, ~operand & 0xFF, 1 - borrowIn);
                    int expectedFlags = flags(sum[0] == 0, true, sum[1] == 0, sum[2] == 0);
                    int opcode = borrowIn == 1 ? OPCODE_SBC_B : OPCODE_SUB_B;
                    Sm83State after = run(accumulator, borrowIn == 1 ? FLAG_C : FLAG_Z | FLAG_H, operand, opcode);
                    assertThat(new int[] {after.a(), after.f()})
                            .as("%02X - %02X - %d", accumulator, operand, borrowIn)
                            .containsExactly(sum[0], expectedFlags);
                    if (borrowIn == 0) {
                        Sm83State compared = run(accumulator, 0, operand, OPCODE_CP_B);
                        assertThat(new int[] {compared.a(), compared.f()}).containsExactly(accumulator, expectedFlags);
                    }
                }
            }
        }
    }

    @Test
    void andXorAndOrSetOnlyZeroAndAndSetsHalfCarry() {
        for (int accumulator = 0; accumulator < 256; accumulator++) {
            for (int operand = 0; operand < 256; operand++) {
                int allFlags = FLAG_Z | FLAG_N | FLAG_H | FLAG_C;
                int and = accumulator & operand;
                int xor = accumulator ^ operand;
                int or = accumulator | operand;
                assertThat(run(accumulator, allFlags, operand, OPCODE_AND_B))
                        .extracting(Sm83State::a, Sm83State::f)
                        .containsExactly(and, flags(and == 0, false, true, false));
                assertThat(run(accumulator, allFlags, operand, OPCODE_XOR_B))
                        .extracting(Sm83State::a, Sm83State::f)
                        .containsExactly(xor, flags(xor == 0, false, false, false));
                assertThat(run(accumulator, allFlags, operand, OPCODE_OR_B))
                        .extracting(Sm83State::a, Sm83State::f)
                        .containsExactly(or, flags(or == 0, false, false, false));
            }
        }
    }

    @Test
    void incrementAndDecrementKeepTheCarryOverEveryValue() {
        for (int value = 0; value < 256; value++) {
            for (int carry : new int[] {0, FLAG_C}) {
                int[] plusOne = rippleAdd(value, 1, 0);
                int[] minusOne = rippleAdd(value, 0xFE, 1);
                Sm83State incremented = run(0, carry, value, 0x04);
                Sm83State decremented = run(0, carry, value, 0x05);
                assertThat(incremented.b()).isEqualTo(plusOne[0]);
                assertThat(incremented.f()).isEqualTo(flags(plusOne[0] == 0, false, plusOne[1] == 1, false) | carry);
                assertThat(decremented.b()).isEqualTo(minusOne[0]);
                assertThat(decremented.f()).isEqualTo(flags(minusOne[0] == 0, true, minusOne[1] == 0, false) | carry);
            }
        }
    }

    /** DAA by its decimal rule: after an addition add 6 and 60 where a digit went past 9; after a subtraction, take. */
    private static int[] decimalAdjust(int accumulator, boolean subtract, boolean halfCarry, boolean carry) {
        int correction = 0;
        boolean carryOut = carry;
        if (subtract) {
            correction -= halfCarry ? 0x06 : 0;
            correction -= carry ? 0x60 : 0;
        } else {
            if (halfCarry || (accumulator & 0x0F) > 9) {
                correction += 0x06;
            }
            if (carry || accumulator > 0x99) {
                correction += 0x60;
                carryOut = true;
            }
        }
        int result = accumulator + correction & 0xFF;
        return new int[] {result, flags(result == 0, subtract, false, carryOut)};
    }

    @Test
    void decimalAdjustFollowsTheDecimalRuleOverEveryAccumulatorAndFlags() {
        for (int accumulator = 0; accumulator < 256; accumulator++) {
            for (int flagsBefore = 0; flagsBefore < 0x100; flagsBefore += 0x10) {
                int[] expected = decimalAdjust(accumulator, (flagsBefore & FLAG_N) != 0, (flagsBefore & FLAG_H) != 0,
                        (flagsBefore & FLAG_C) != 0);
                Sm83State after = run(accumulator, flagsBefore, 0, OPCODE_DAA);
                assertThat(new int[] {after.a(), after.f()})
                        .as("DAA of %02X with flags %02X", accumulator, flagsBefore)
                        .containsExactly(expected);
            }
        }
    }

    @Test
    void addingAddsToHlCarriesFromBitsElevenAndFifteenAndKeepsZero() {
        int[] samples = {0x0000, 0x0001, 0x00FF, 0x0FFF, 0x1000, 0x7FFF, 0x8000, 0x8FFF, 0xF000, 0xFFFF, 0x1234,
            0xABCD};
        for (int hl : samples) {
            for (int bc : samples) {
                for (int zero : new int[] {0, FLAG_Z}) {
                    Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).hl(hl).bc(bc)
                            .f(zero | FLAG_N)).load(START, 0x09);
                    bench.instruction();
                    int sum = hl + bc;
                    boolean halfCarry = (hl & 0x0FFF) + (bc & 0x0FFF) > 0x0FFF;
                    assertThat(bench.state().h() << 8 | bench.state().l()).isEqualTo(sum & 0xFFFF);
                    assertThat(bench.state().f()).isEqualTo(zero | flags(false, false, halfCarry, sum > 0xFFFF));
                }
            }
        }
    }

    @Test
    void addingASignedByteToTheStackPointerTakesTheFlagsFromItsLowByte() {
        for (int stackPointer : new int[] {0x0000, 0x00FF, 0x0F0F, 0x8080, 0xFFF0, 0xFFFF, 0x1234}) {
            for (int offset = 0; offset < 256; offset++) {
                int[] lowSum = rippleAdd(stackPointer & 0xFF, offset, 0);
                int expectedFlags = flags(false, false, lowSum[1] == 1, lowSum[2] == 1);
                int expected = stackPointer + (byte) offset & 0xFFFF;
                Sm83Bench added = new Sm83Bench().start(Sm83StartState.at(START).sp(stackPointer).f(0xF0))
                        .load(START, 0xE8, offset);
                added.instruction();
                assertThat(added.state()).extracting(Sm83State::sp, Sm83State::f)
                        .containsExactly(expected, expectedFlags);
                Sm83Bench loaded = new Sm83Bench().start(Sm83StartState.at(START).sp(stackPointer).f(0xF0))
                        .load(START, 0xF8, offset);
                loaded.instruction();
                assertThat(loaded.state()).extracting(Sm83State::h, Sm83State::l, Sm83State::sp, Sm83State::f)
                        .containsExactly(expected >> 8, expected & 0xFF, stackPointer, expectedFlags);
            }
        }
    }

    @Test
    void theRotationsAndShiftsOfCbMoveEveryBitWhereTheyShould() {
        for (int value = 0; value < 256; value++) {
            for (int carryIn = 0; carryIn < 2; carryIn++) {
                int[][] expected = {
                    {(value << 1 | value >> 7) & 0xFF, value >> 7},
                    {(value >> 1 | value << 7) & 0xFF, value & 1},
                    {(value << 1 | carryIn) & 0xFF, value >> 7},
                    {value >> 1 | carryIn << 7, value & 1},
                    {value << 1 & 0xFF, value >> 7},
                    {value >> 1 | value & 0x80, value & 1},
                    {(value << 4 | value >> 4) & 0xFF, 0},
                    {value >> 1, value & 1},
                };
                for (int operation = 0; operation < 8; operation++) {
                    Sm83State after = run(0, carryIn == 1 ? FLAG_C | FLAG_N | FLAG_H : FLAG_Z, value, PREFIX,
                            operation << 3);
                    int result = expected[operation][0];
                    assertThat(new int[] {after.b(), after.f()}).as("operation %d on %02X", operation, value)
                            .containsExactly(result, flags(result == 0, false, false, expected[operation][1] == 1));
                }
            }
        }
    }

    @Test
    void theRotationsOfTheAccumulatorAlwaysClearZero() {
        for (int value = 0; value < 256; value++) {
            for (int carryIn = 0; carryIn < 2; carryIn++) {
                int[][] expected = {
                    {(value << 1 | value >> 7) & 0xFF, value >> 7},
                    {(value >> 1 | value << 7) & 0xFF, value & 1},
                    {(value << 1 | carryIn) & 0xFF, value >> 7},
                    {value >> 1 | carryIn << 7, value & 1},
                };
                for (int operation = 0; operation < 4; operation++) {
                    Sm83State after = run(value, carryIn == 1 ? 0xF0 : FLAG_Z, 0, operation << 3 | 0x07);
                    assertThat(new int[] {after.a(), after.f()}).as("operation %d on %02X", operation, value)
                            .containsExactly(expected[operation][0], flags(false, false, false,
                                    expected[operation][1] == 1));
                }
            }
        }
    }

    @Test
    void bitTestsResetsAndSetsTouchOnlyTheirBit() {
        for (int value = 0; value < 256; value++) {
            for (int bit = 0; bit < 8; bit++) {
                Sm83State tested = run(0, FLAG_N | FLAG_C, value, PREFIX, 0x40 | bit << 3);
                assertThat(tested.f()).isEqualTo(flags((value >> bit & 1) == 0, false, true, true));
                assertThat(run(0, 0xF0, value, PREFIX, 0x80 | bit << 3))
                        .extracting(Sm83State::b, Sm83State::f).containsExactly(value & ~(1 << bit), 0xF0);
                assertThat(run(0, 0, value, PREFIX, 0xC0 | bit << 3))
                        .extracting(Sm83State::b, Sm83State::f).containsExactly(value | 1 << bit, 0);
            }
        }
    }

    @Test
    void complementAndTheCarryInstructionsSetTheirFlags() {
        assertThat(run(0x35, FLAG_Z | FLAG_C, 0, 0x2F)).extracting(Sm83State::a, Sm83State::f)
                .containsExactly(0xCA, FLAG_Z | FLAG_N | FLAG_H | FLAG_C);
        assertThat(run(0x35, FLAG_Z | FLAG_N | FLAG_H, 0, 0x37).f()).isEqualTo(FLAG_Z | FLAG_C);
        assertThat(run(0x35, FLAG_N | FLAG_H | FLAG_C, 0, 0x3F).f()).isZero();
        assertThat(run(0x35, FLAG_Z, 0, 0x3F).f()).isEqualTo(FLAG_Z | FLAG_C);
    }
}
