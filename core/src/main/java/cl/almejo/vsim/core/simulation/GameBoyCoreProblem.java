package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * Something wrong with a «Núcleo Game Boy (SM83)» in the Problemas list: it stopped by itself (an opcode that does not
 * exist, a read nobody answered, in conflict or undefined; it stays stopped until RST) or an input it reads is not a
 * 0 or a 1 (the clock, RST, IRQ: shown while it lasts, the core went on as if they were 0 or nothing). {@code netId}
 * is no net: a stable key made of the part and the cause, so the list keeps its place across refreshes.
 *
 * @param netId       {@code game-boy-core:<componentId>:<cause>}
 * @param componentId the part
 * @param cause       what is wrong
 * @param address     the address of the opcode or of the read, {@code -1} for an undefined input
 */
public record GameBoyCoreProblem(String netId, String componentId, Cause cause, int address) implements Problem {

    /** The start of every problem's key. */
    public static final String PREFIX = "game-boy-core:";
    /** An {@code address} that means «none». */
    public static final int NO_ADDRESS = -1;

    /** What is wrong. */
    public enum Cause {
        /** One of the eleven opcodes the SM83 does not have; stops it. */
        ILLEGAL_OPCODE,
        /** A read nobody answered (Z), without «Leer FF»; stops it. */
        UNANSWERED_READ,
        /** A read two drivers answered with different values; stops it. */
        CONFLICT_READ,
        /** A read whose data wires were undefined; stops it. */
        UNDEFINED_READ,
        /** CLK is driven Z or in conflict, so there is no edge. */
        UNDEFINED_CLOCK,
        /** RST was not a 0 or a 1 at the last edge: it did not reset. */
        UNDEFINED_RESET,
        /** IRQ was not all 0s and 1s at the last edge: no interrupt was taken. */
        UNDEFINED_INTERRUPTS;

        /** Whether the core stays stopped until RST because of this cause. */
        public boolean stopsTheCore() {
            return ordinal() <= UNDEFINED_READ.ordinal();
        }
    }

    public GameBoyCoreProblem {
        Objects.requireNonNull(netId, "netId");
        Objects.requireNonNull(componentId, "componentId");
        Objects.requireNonNull(cause, "cause");
    }

    /** Warnings are only listed; a core stopped by itself is an error and counts on the red badge. */
    public boolean isWarning() {
        return !cause.stopsTheCore();
    }

    /** The problem {@code cause} of part {@code componentId}. */
    public static GameBoyCoreProblem of(String componentId, Cause cause, int address) {
        return new GameBoyCoreProblem(PREFIX + componentId + ":" + cause.name(), componentId, cause, address);
    }
}
