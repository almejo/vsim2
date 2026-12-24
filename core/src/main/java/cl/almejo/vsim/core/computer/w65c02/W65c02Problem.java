package cl.almejo.vsim.core.computer.w65c02;

import java.util.Objects;

/**
 * Why the processor stopped by itself: a read whose byte it needed had no good answer. It stays stopped until a reset,
 * so the problem is seen in the part and in Problemas instead of the program running on a wrong byte.
 *
 * @param kind    what went wrong
 * @param address the address read
 */
public record W65c02Problem(Kind kind, int address) {

    /** The kinds of problem that stop the processor. */
    public enum Kind {
        /** Nobody answered (Z). */
        UNANSWERED_READ,
        /** Two drivers answered with different values. */
        CONFLICT_READ,
        /** The data wires were undefined. */
        UNDEFINED_READ
    }

    public W65c02Problem {
        Objects.requireNonNull(kind, "kind");
    }

    /** The problem of a read at {@code address} that came back as {@code answer}, a {@link W65c02Bus} failure. */
    static W65c02Problem ofRead(int answer, int address) {
        Kind kind = switch (answer) {
            case W65c02Bus.UNANSWERED -> Kind.UNANSWERED_READ;
            case W65c02Bus.CONFLICT -> Kind.CONFLICT_READ;
            default -> Kind.UNDEFINED_READ;
        };
        return new W65c02Problem(kind, address);
    }
}
