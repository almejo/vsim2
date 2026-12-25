package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * Something wrong with a «CPU 6502 (W65C02S)» in the Problemas list: it stopped by itself on a read without a good
 * answer (until RESB), it ran an opcode the chip keeps for later, or one of its inputs is loose or is not a 0 or a 1.
 * {@code netId} is no net: a stable key of the part, the cause and the pin, so the list keeps its place.
 *
 * @param netId       {@code cpu-6502:<componentId>:<cause>[:<pin>]}
 * @param componentId the part
 * @param cause       what is wrong
 * @param address     the address of the read or of the opcode, {@link #NO_ADDRESS} for an input
 * @param pin         the name of the input, empty for the rest
 */
public record Cpu6502Problem(String netId, String componentId, Cause cause, int address, String pin)
        implements PartProblem {

    /** An {@code address} that means «none». */
    public static final int NO_ADDRESS = -1;
    private static final String PREFIX = "cpu-6502:";

    /** What is wrong. */
    public enum Cause {
        /** A read it needed and nobody answered (Z); stops it. */
        UNANSWERED_READ,
        /** A read two drivers answered with different values; stops it. */
        CONFLICT_READ,
        /** A read whose data wires were undefined; stops it. */
        UNDEFINED_READ,
        /** An opcode the chip does not use yet: it does nothing, and the program is likely lost. */
        RESERVED_OPCODE,
        /** PHI2 is driven Z or in conflict, so there is no edge. */
        UNDEFINED_CLOCK,
        /** PHI2 is joined to nothing: the CPU does not run. */
        LOOSE_CLOCK,
        /** Another input is not a 0 or a 1: it counts as 1, which asks for nothing. */
        UNDEFINED_INPUT,
        /** Another input is joined to nothing: it counts as 1; the real chip needs it tied to 1. */
        LOOSE_INPUT
    }

    public Cpu6502Problem {
        Objects.requireNonNull(netId, "netId");
        Objects.requireNonNull(componentId, "componentId");
        Objects.requireNonNull(cause, "cause");
        Objects.requireNonNull(pin, "pin");
    }

    /** Whether the CPU goes on in spite of it: a warning is only listed, an error counts on the red badge. */
    @Override
    public boolean isWarning() {
        return switch (cause) {
            case UNANSWERED_READ, CONFLICT_READ, UNDEFINED_READ -> false;
            case RESERVED_OPCODE, UNDEFINED_CLOCK, LOOSE_CLOCK, UNDEFINED_INPUT, LOOSE_INPUT -> true;
        };
    }

    /** The problem {@code cause} of part {@code componentId} at {@code address}. */
    public static Cpu6502Problem at(String componentId, Cause cause, int address) {
        return new Cpu6502Problem(PREFIX + componentId + ":" + cause.name(), componentId, cause, address, "");
    }

    /** The problem {@code cause} of the input {@code pin} of part {@code componentId}. */
    public static Cpu6502Problem ofInput(String componentId, Cause cause, String pin) {
        return new Cpu6502Problem(PREFIX + componentId + ":" + cause.name() + ":" + pin, componentId, cause,
                NO_ADDRESS, pin);
    }
}
