package cl.almejo.vsim.core.computer.sm83;

import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.BYTE;
import static cl.almejo.vsim.core.computer.sm83.Sm83Registers.WORD;

/**
 * The arithmetic and its flags, adapted from {@code ALU}, {@code OperationDAA}, {@code OperationCB_aHL} and the 16-bit
 * additions of OSOM, the user's emulator: the same sums and flags, on plain numbers instead of OSOM's registers.
 */
final class Sm83Alu {

    /** The eight operations of the ALU rows (80–BF and the immediates C6–FE), by their 3-bit code. */
    static final int ADD = 0;
    static final int ADD_WITH_CARRY = 1;
    static final int SUBTRACT = 2;
    static final int SUBTRACT_WITH_CARRY = 3;
    static final int AND = 4;
    static final int XOR = 5;
    static final int OR = 6;
    static final int COMPARE = 7;

    /** The rotations and shifts of CB 00–3F, by their 3-bit code (the first four are also RLCA RRCA RLA RRA). */
    static final int ROTATE_LEFT_CIRCULAR = 0;
    static final int ROTATE_RIGHT_CIRCULAR = 1;
    static final int ROTATE_LEFT = 2;
    static final int ROTATE_RIGHT = 3;
    static final int SHIFT_LEFT_ARITHMETIC = 4;
    static final int SHIFT_RIGHT_ARITHMETIC = 5;
    static final int SWAP = 6;
    static final int SHIFT_RIGHT_LOGICAL = 7;

    private static final int NIBBLE = 0x0F;
    private static final int TWELVE_BITS = 0x0FFF;
    private static final int BIT_SEVEN = 0x80;
    private static final int LAST_BIT = 7;
    private static final int NIBBLE_BITS = 4;
    /** In {@code a ^ b ^ (a + b)} the bits that received a carry: the one into bit 4 (H) and into bit 8 (C). */
    private static final int CARRY_INTO_BIT_FOUR = 0x10;
    private static final int CARRY_INTO_BIT_EIGHT = 0x100;
    private static final int LOW_DIGIT_CORRECTION = 0x06;
    private static final int HIGH_DIGIT_CORRECTION = 0x60;
    private static final int HIGHEST_DECIMAL_BYTE = 0x99;
    private static final int LAST_DECIMAL_DIGIT = 9;

    private Sm83Alu() {
    }

    /** One of the eight operations of the ALU on A and {@code value}: A and the flags change (CP: only the flags). */
    static void operate(Sm83Registers registers, int operation, int value) {
        switch (operation) {
            case ADD -> registers.a = add(registers, value, 0);
            case ADD_WITH_CARRY -> registers.a = add(registers, value, registers.carry());
            case SUBTRACT -> registers.a = subtract(registers, value, 0);
            case SUBTRACT_WITH_CARRY -> registers.a = subtract(registers, value, registers.carry());
            case AND -> registers.a = logic(registers, registers.a & value, true);
            case XOR -> registers.a = logic(registers, registers.a ^ value, false);
            case OR -> registers.a = logic(registers, registers.a | value, false);
            case COMPARE -> subtract(registers, value, 0);
            default -> throw new IllegalArgumentException("Not an ALU operation: " + operation);
        }
    }

    private static int add(Sm83Registers registers, int value, int carry) {
        int oldValue = registers.a;
        int result = oldValue + value + carry;
        registers.setFlags((result & BYTE) == 0, false, (oldValue & NIBBLE) + (value & NIBBLE) + carry > NIBBLE,
                result > BYTE);
        return result & BYTE;
    }

    private static int subtract(Sm83Registers registers, int value, int carry) {
        int oldValue = registers.a;
        int result = oldValue - value - carry;
        registers.setFlags((result & BYTE) == 0, true, (oldValue & NIBBLE) < (value & NIBBLE) + carry,
                oldValue < value + carry);
        return result & BYTE;
    }

    private static int logic(Sm83Registers registers, int result, boolean halfCarry) {
        registers.setFlags(result == 0, false, halfCarry, false);
        return result;
    }

    /** INC of an 8-bit value: the carry stays. */
    static int increment(Sm83Registers registers, int value) {
        int result = value + 1 & BYTE;
        registers.setFlags(result == 0, false, (value & NIBBLE) == NIBBLE, registers.flag(Sm83Registers.FLAG_CARRY));
        return result;
    }

    /** DEC of an 8-bit value: the carry stays. */
    static int decrement(Sm83Registers registers, int value) {
        int result = value - 1 & BYTE;
        registers.setFlags(result == 0, true, (value & NIBBLE) == 0, registers.flag(Sm83Registers.FLAG_CARRY));
        return result;
    }

    /** ADD HL,rr: carries from bits 11 and 15, zero stays. */
    static void addToHl(Sm83Registers registers, int value) {
        int before = registers.hl();
        int result = before + value;
        registers.setFlags(registers.flag(Sm83Registers.FLAG_ZERO), false,
                (value & TWELVE_BITS) + (before & TWELVE_BITS) > TWELVE_BITS, result > WORD);
        registers.setHl(result & WORD);
    }

    /** SP plus a signed byte (ADD SP,e and LD HL,SP+e): the carries are those of the low byte, Z and N are 0. */
    static int addSignedToStackPointer(Sm83Registers registers, int offsetByte) {
        int base = registers.sp;
        int offset = (byte) offsetByte;
        int result = base + offset;
        int carries = base ^ offset ^ result;
        registers.setFlags(false, false, (carries & CARRY_INTO_BIT_FOUR) != 0, (carries & CARRY_INTO_BIT_EIGHT) != 0);
        return result & WORD;
    }

    /** DAA: turns A, the binary result of adding or subtracting two decimal bytes, into their decimal result. */
    static void decimalAdjust(Sm83Registers registers) {
        int value = registers.a;
        boolean carry = registers.flag(Sm83Registers.FLAG_CARRY);
        boolean halfCarry = registers.flag(Sm83Registers.FLAG_HALF_CARRY);
        boolean subtract = registers.flag(Sm83Registers.FLAG_SUBTRACT);
        if (subtract) {
            value -= halfCarry ? LOW_DIGIT_CORRECTION : 0;
            value -= carry ? HIGH_DIGIT_CORRECTION : 0;
        } else {
            if (halfCarry || (value & NIBBLE) > LAST_DECIMAL_DIGIT) {
                value += LOW_DIGIT_CORRECTION;
            }
            if (carry || registers.a > HIGHEST_DECIMAL_BYTE) {
                value += HIGH_DIGIT_CORRECTION;
                carry = true;
            }
        }
        registers.a = value & BYTE;
        registers.setFlags(registers.a == 0, subtract, false, carry);
    }

    /** One of the rotations and shifts of CB on {@code value}; Z follows the result. */
    static int rotateOrShift(Sm83Registers registers, int operation, int value) {
        int carryIn = registers.carry();
        int result = switch (operation) {
            case ROTATE_LEFT_CIRCULAR -> value << 1 | value >> LAST_BIT;
            case ROTATE_RIGHT_CIRCULAR -> value >> 1 | value << LAST_BIT;
            case ROTATE_LEFT -> value << 1 | carryIn;
            case ROTATE_RIGHT -> value >> 1 | carryIn << LAST_BIT;
            case SHIFT_LEFT_ARITHMETIC -> value << 1;
            case SHIFT_RIGHT_ARITHMETIC -> value >> 1 | value & BIT_SEVEN;
            case SWAP -> value << NIBBLE_BITS | value >> NIBBLE_BITS;
            case SHIFT_RIGHT_LOGICAL -> value >> 1;
            default -> throw new IllegalArgumentException("Not a rotation: " + operation);
        } & BYTE;
        boolean carryOut = switch (operation) {
            case ROTATE_LEFT_CIRCULAR, ROTATE_LEFT, SHIFT_LEFT_ARITHMETIC -> (value & BIT_SEVEN) != 0;
            case SWAP -> false;
            default -> (value & 1) != 0;
        };
        registers.setFlags(result == 0, false, false, carryOut);
        return result;
    }

    /** RLCA, RRCA, RLA and RRA: the rotation of CB on A, but Z always 0. */
    static void rotateAccumulator(Sm83Registers registers, int operation) {
        registers.a = rotateOrShift(registers, operation, registers.a);
        registers.f &= ~Sm83Registers.FLAG_ZERO;
    }

    /** BIT: Z says whether {@code bit} of {@code value} is 0; H is 1 and the carry stays. */
    static void testBit(Sm83Registers registers, int bit, int value) {
        registers.setFlags((value >> bit & 1) == 0, false, true, registers.flag(Sm83Registers.FLAG_CARRY));
    }
}
