package cl.almejo.vsim.core.computer.w65c02;

/**
 * What the processor reads and writes through: the wires of its address and data pins. The core calls exactly one of
 * these methods in every cycle it does, also for the reads whose byte it drops. A read that nobody answered, that two
 * answered with different values, or that came back undefined is one of the negative constants, never a made-up byte.
 */
public interface W65c02Bus {

    /** Nobody drove the data wires (Z). */
    int UNANSWERED = -1;
    /** Two drivers disagreed on the data wires. */
    int CONFLICT = -2;
    /** The data wires were undefined (X). */
    int UNDEFINED = -3;

    /** The byte at {@code address} (0–FFFF), 0–255, or {@link #UNANSWERED}, {@link #CONFLICT} or {@link #UNDEFINED}. */
    int read(int address);

    /** Writes {@code value} (0–255) at {@code address} (0–FFFF). */
    void write(int address, int value);
}
