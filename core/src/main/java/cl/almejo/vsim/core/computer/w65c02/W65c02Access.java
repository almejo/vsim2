package cl.almejo.vsim.core.computer.w65c02;

import java.util.Objects;

/**
 * The bus access of one cycle, for the part's pins and for the painter. This chip uses the bus in every cycle; the
 * reads it makes while busy inside have {@code used} false: their byte is dropped.
 *
 * @param address the address on the bus, 0–FFFF
 * @param value   the byte read or written, 0–255, or {@link #UNKNOWN} for a dropped or failed read nobody answered well
 * @param kind    read (RWB = 1) or write (RWB = 0)
 * @param used    whether the processor does something with the byte
 * @param signal  what the pins SYNC, VPB and MLB tell about the cycle
 */
public record W65c02Access(int address, int value, Kind kind, boolean used, Signal signal) {

    /** The {@code value} of a read without a good answer. */
    public static final int UNKNOWN = -1;

    /** The direction of the access. */
    public enum Kind {
        READ,
        WRITE
    }

    /** What the cycle is for, as the chip tells it outside; never two of them at once. */
    public enum Signal {
        /** Nothing special: SYNC = 0, VPB = 1, MLB = 1. */
        NONE,
        /** The fetch of an opcode: SYNC = 1. */
        OPCODE_FETCH,
        /** The read of an interrupt's address: VPB = 0. */
        VECTOR_PULL,
        /** The three last cycles of an instruction that reads, changes and writes memory: MLB = 0. */
        MEMORY_LOCK
    }

    public W65c02Access {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(signal, "signal");
    }
}
