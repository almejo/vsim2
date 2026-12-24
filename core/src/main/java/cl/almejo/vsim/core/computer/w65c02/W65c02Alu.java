package cl.almejo.vsim.core.computer.w65c02;

/**
 * Additions and subtractions, in binary and in decimal, with the flags they leave. In decimal the W65C02S leaves N and
 * Z of the corrected result (the first 6502 did not); a byte that is not two decimal digits gives what the chip gives.
 */
final class W65c02Alu {

    private static final int BYTE = 0xFF;
    private static final int CARRY_OUT = 0x100;
    private static final int SIGN = 0x80;
    private static final int LOW_DIGIT = 0x0F;
    private static final int HIGH_DIGIT = 0xF0;
    private static final int TEN = 0x0A;
    /** What skips A–F in the low digit. */
    private static final int LOW_CORRECTION = 0x06;
    /** What skips A–F in the high digit. */
    private static final int HIGH_CORRECTION = 0x60;
    /** The low digit's carry into the high one. */
    private static final int DIGIT_CARRY = 0x10;
    /** From here on the high digit of a decimal sum needs its correction. */
    private static final int HIGH_DIGIT_LIMIT = 0xA0;

    /**
     * A result with its carry and overflow; N and Z come from {@code value}.
     *
     * @param value    the byte, 0–255
     * @param carry    C
     * @param overflow V
     */
    record Result(int value, boolean carry, boolean overflow) {
    }

    private W65c02Alu() {
    }

    static Result add(int left, int right, boolean carry, boolean decimal) {
        return decimal ? addDecimal(left, right, carry) : addBinary(left, right, carry);
    }

    static Result subtract(int left, int right, boolean carry, boolean decimal) {
        Result binary = addBinary(left, right ^ BYTE, carry);
        return decimal ? new Result(subtractDecimal(left, right, carry), binary.carry(), binary.overflow()) : binary;
    }

    private static Result addBinary(int left, int right, boolean carry) {
        int sum = left + right + (carry ? 1 : 0);
        return new Result(sum & BYTE, sum >= CARRY_OUT, overflows(left, right, sum));
    }

    /** Both operands have the same sign and the result the other one. */
    private static boolean overflows(int left, int right, int sum) {
        return ((left ^ sum) & (right ^ sum) & SIGN) != 0;
    }

    private static Result addDecimal(int left, int right, boolean carry) {
        int low = (left & LOW_DIGIT) + (right & LOW_DIGIT) + (carry ? 1 : 0);
        if (low >= TEN) {
            low = (low + LOW_CORRECTION & LOW_DIGIT) + DIGIT_CARRY;
        }
        int sum = (left & HIGH_DIGIT) + (right & HIGH_DIGIT) + low;
        boolean overflow = overflows(left, right, sum);
        if (sum >= HIGH_DIGIT_LIMIT) {
            sum += HIGH_CORRECTION;
        }
        return new Result(sum & BYTE, sum >= CARRY_OUT, overflow);
    }

    private static int subtractDecimal(int left, int right, boolean carry) {
        int borrow = carry ? 0 : 1;
        int difference = left - right - borrow;
        if (difference < 0) {
            difference -= HIGH_CORRECTION;
        }
        if ((left & LOW_DIGIT) - (right & LOW_DIGIT) - borrow < 0) {
            difference -= LOW_CORRECTION;
        }
        return difference & BYTE;
    }
}
