package cl.almejo.vsim.core.computer.sm83;

/**
 * The four flags of register F, as masks: Z, N, H and C live in bits 7–4 and the low four bits of F do not exist. The
 * one place that says which bit is which, for the core, the part and the painter.
 */
public final class Sm83Flags {

    /** Z: the result was zero. */
    public static final int ZERO = 0x80;
    /** N: the last operation was a subtraction. */
    public static final int SUBTRACT = 0x40;
    /** H: carry (or borrow) between bits 3 and 4, or 11 and 12 in a 16-bit addition. */
    public static final int HALF_CARRY = 0x20;
    /** C: carry (or borrow) out of the top bit. */
    public static final int CARRY = 0x10;
    /** The bits of F that exist; the others always read 0. */
    public static final int ALL = ZERO | SUBTRACT | HALF_CARRY | CARRY;

    private Sm83Flags() {
    }

    /** Whether the flag of {@code mask} is 1 in {@code flags}. */
    public static boolean isSet(int flags, int mask) {
        return (flags & mask) != 0;
    }
}
