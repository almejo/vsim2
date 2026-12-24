package cl.almejo.vsim.core.computer.riscv;

/**
 * What is outside the processor: words of 32 bits at addresses that are multiples of 4. {@link Rv32Core#step} calls it
 * at most once, for the access it had shown since the previous edge.
 */
public interface Rv32Bus {

    /**
     * The word at {@code address}, made with {@link #answer}: its bits and which of its bytes nobody gave (Z, a
     * conflict or an undefined value).
     */
    long read(int address);

    /** Writes the bytes of {@code value} whose bit in {@code mask} is 1 (bit 0 for the lowest byte). */
    void write(int address, int value, int mask);

    /**
     * The answer of a read as one number, so that a read allocates nothing: {@code word}, and in
     * {@code undefinedBytes} one bit per byte that is not fully defined (0 when the whole word is good).
     */
    static long answer(int word, int undefinedBytes) {
        return (long) undefinedBytes << Integer.SIZE | Integer.toUnsignedLong(word);
    }

    /** The word of an {@link #answer}. */
    static int word(long answer) {
        return (int) answer;
    }

    /** The bytes of an {@link #answer} that are not defined, one bit per byte. */
    static int undefinedBytes(long answer) {
        return (int) (answer >>> Integer.SIZE);
    }
}
