package cl.almejo.vsim.core.computer.sm83;

import java.util.Objects;

/**
 * Why the processor stopped by itself: it keeps stopped (mode {@code STOPPED_BY_PROBLEM}) until a reset, so the problem
 * is seen in the part and in Problemas instead of the program running on a wrong byte.
 *
 * @param kind    what went wrong
 * @param address for an illegal opcode, the address of the opcode; for a failed read or an access during DMA, the
 *                address
 */
public record Sm83Problem(Kind kind, int address) {

    /** The kinds of problem that stop the processor. */
    public enum Kind {
        /** One of the eleven opcodes the SM83 does not have (D3, DB, DD, E3, E4, EB, EC, ED, F4, FC, FD). */
        ILLEGAL_OPCODE,
        /** A read nobody answered (Z), without «Leer FF». */
        UNANSWERED_READ,
        /** A read answered by two drivers with different values. */
        CONFLICT_READ,
        /** A read whose data wires were undefined. */
        UNDEFINED_READ,
        /** An access that needs the bus while another part owns it (DMA), without «Leer FF». */
        BUS_DURING_DMA
    }

    public Sm83Problem {
        Objects.requireNonNull(kind, "kind");
    }
}
