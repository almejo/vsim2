package cl.almejo.vsim.core.computer.riscv;

import java.util.Objects;

/**
 * What the processor shows on its bus between two clock edges, for the part's pins and for the painter. The next edge
 * takes the answer of a read, or ends a write.
 *
 * @param address the address of a word, always a multiple of 4; with {@code NONE}, the one of the last access, so the
 *                address pins need not move
 * @param value   the word to write, each byte already in its lane and 0 in the lanes not written; 0 when not writing
 * @param mask    one bit per byte of the word, bit 0 for the lowest: the bytes to write, or the ones a read needs
 * @param kind    whether it is a read, a write or no access
 */
public record Rv32Access(int address, int value, int mask, Kind kind) {

    /** The mask of a whole word. */
    public static final int WHOLE_WORD = 0b1111;

    /** What the processor does on the bus. */
    public enum Kind {
        READ,
        WRITE,
        NONE
    }

    public Rv32Access {
        Objects.requireNonNull(kind, "kind");
    }
}
