package cl.almejo.vsim.core.computer.w65c02;

/**
 * The bits of the status register P. The chip keeps six; bit 5 and B are not kept, they only exist in the byte that is
 * pushed: both 1, except B in an interrupt.
 */
public final class W65c02Flags {

    /** N: bit 7 of the last result. */
    public static final int NEGATIVE = 0x80;
    /** V: the signed result did not fit. */
    public static final int OVERFLOW = 0x40;
    /** Bit 5, always 1 in the pushed byte. */
    public static final int ALWAYS_ONE = 0x20;
    /** B: 1 in the byte PHP and BRK push, 0 in an interrupt's. */
    public static final int BREAK = 0x10;
    /** D: ADC and SBC work in decimal. */
    public static final int DECIMAL = 0x08;
    /** I: IRQB is not served. */
    public static final int INTERRUPTS_DISABLED = 0x04;
    /** Z: the last result was 0. */
    public static final int ZERO = 0x02;
    /** C: carry of an addition, «no borrow» of a subtraction. */
    public static final int CARRY = 0x01;

    /** The flags the chip really keeps. */
    static final int KEPT = NEGATIVE | OVERFLOW | DECIMAL | INTERRUPTS_DISABLED | ZERO | CARRY;

    private W65c02Flags() {
    }

    /** Whether the flag of {@code mask} is 1 in {@code status}. */
    public static boolean isSet(int status, int mask) {
        return (status & mask) != 0;
    }

    /** {@code status} with the flag of {@code mask} as {@code value}. */
    static int with(int status, int mask, boolean value) {
        return value ? status | mask : status & ~mask;
    }
}
