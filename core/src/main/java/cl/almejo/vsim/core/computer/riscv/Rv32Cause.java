package cl.almejo.vsim.core.computer.riscv;

/** The causes of a trap, as {@code mcause} holds them. */
public final class Rv32Cause {

    /** The bit of {@code mcause} that tells an interrupt from an exception. */
    public static final int INTERRUPT = 1 << 31;

    public static final int FETCH_ACCESS_FAULT = 1;
    public static final int ILLEGAL_INSTRUCTION = 2;
    public static final int BREAKPOINT = 3;
    public static final int MISALIGNED_LOAD = 4;
    public static final int LOAD_ACCESS_FAULT = 5;
    /** Of a store, an SC or an AMO. */
    public static final int MISALIGNED_STORE = 6;
    /** Of a store, an SC or an AMO. */
    public static final int STORE_ACCESS_FAULT = 7;
    public static final int CALL_FROM_USER = 8;
    public static final int CALL_FROM_MACHINE = 11;

    private Rv32Cause() {
    }

    /** Whether {@code cause}, as {@code mcause} holds it, is an interrupt and not an exception. */
    public static boolean isInterrupt(int cause) {
        return (cause & INTERRUPT) != 0;
    }

    /** The number of {@code cause} without the bit that tells an interrupt. */
    public static int number(int cause) {
        return cause & ~INTERRUPT;
    }
}
