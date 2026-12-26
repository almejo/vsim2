package cl.almejo.vsim.core.computer.riscv;

import java.util.Objects;

/**
 * Why the processor stopped by itself: it keeps stopped until a reset, with its registers as they were before the
 * instruction, so the problem is seen in the part and in Problemas instead of the program running wild.
 *
 * @param kind    what went wrong
 * @param cause   the cause as {@code mcause} says it (see {@link Rv32Cause}): of the trap without a handler, or of the
 *                access fault the unanswered read would have been, which tells a fetch from a load and an AMO
 * @param address where the instruction starts
 * @param value   what {@code mtval} would hold: the address read or the misaligned one, the illegal instruction, or 0
 */
public record Rv32Problem(Kind kind, int cause, int address, int value) {

    /** The kinds of problem that stop the processor. */
    public enum Kind {
        /** A trap while the program had never written {@code mtvec}: there is no handler to jump to. */
        TRAP_WITHOUT_HANDLER,
        /** A read whose needed bytes nobody gave, with {@link Rv32Options.UnansweredRead#STOP}. */
        UNANSWERED_READ
    }

    public Rv32Problem {
        Objects.requireNonNull(kind, "kind");
    }
}
