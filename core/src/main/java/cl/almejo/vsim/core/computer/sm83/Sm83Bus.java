package cl.almejo.vsim.core.computer.sm83;

/**
 * What the processor reads and writes through: the wires of its address, data and RD/WR pins. The core calls exactly
 * one of these methods in a machine cycle, or none in an internal cycle. A read that nobody answered, that two answered
 * with different values, or that came back undefined is one of the negative constants, never a made-up byte.
 */
public interface Sm83Bus {

    /** Nobody drove the data wires (Z): the read stops the processor, or reads FF with «Leer FF». */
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
