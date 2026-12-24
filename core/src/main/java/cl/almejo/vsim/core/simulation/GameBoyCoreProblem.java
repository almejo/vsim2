package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * Something wrong with a «Núcleo Game Boy (SM83)» in the Problemas list: it stopped by itself (an opcode that does not
 * exist, a read nobody answered, in conflict or undefined, an access that needed the bus during DMA; it stays stopped
 * until RST), it lost an access during DMA and went on, or an input it reads is not a 0 or a 1 (the clock, RST, IRQ,
 * DMA: shown while it lasts, the core went on as if they were 0 or nothing). {@code netId}
 * is no net: a stable key made of the part and the cause, so the list keeps its place across refreshes.
 *
 * @param netId       {@code game-boy-core:<componentId>:<cause>}
 * @param componentId the part
 * @param cause       what is wrong
 * @param address     the address of the opcode or of the read, {@code -1} for an undefined input
 */
public record GameBoyCoreProblem(String netId, String componentId, Cause cause, int address)
        implements GameBoyPartProblem {

    /** The start of every problem's key. */
    public static final String PREFIX = GameBoyBlock.CORE.prefix();
    /** An {@code address} that means «none». */
    public static final int NO_ADDRESS = -1;

    /** What is wrong. */
    public enum Cause {
        /** One of the eleven opcodes the SM83 does not have; stops it. */
        ILLEGAL_OPCODE(true),
        /** A read nobody answered (Z), without «Leer FF»; stops it. */
        UNANSWERED_READ(true),
        /** A read two drivers answered with different values; stops it. */
        CONFLICT_READ(true),
        /** A read whose data wires were undefined; stops it. */
        UNDEFINED_READ(true),
        /** An access that needed the bus while the video's DMA owned it, without «Leer FF»; stops it. */
        BUS_DURING_DMA(true),
        /** The same with «Leer FF»: the read gave FF or the write was lost; it went on (a warning). */
        BUS_DURING_DMA_LOST(false),
        /** CLK is driven Z or in conflict, so there is no edge. */
        UNDEFINED_CLOCK(false),
        /** RST was not a 0 or a 1 at the last edge: it did not reset. */
        UNDEFINED_RESET(false),
        /** IRQ was not all 0s and 1s at the last edge: no interrupt was taken. */
        UNDEFINED_INTERRUPTS(false),
        /** DMA was not a 0 or a 1: the core went on as if it were 0. */
        UNDEFINED_DMA(false);

        private final boolean stopsTheCore;

        Cause(boolean stopsTheCore) {
            this.stopsTheCore = stopsTheCore;
        }

        /** Whether the core stays stopped until RST because of this cause. */
        public boolean stopsTheCore() {
            return stopsTheCore;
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

    /** Whether {@code address} says where: a stopped core knows the address, an undefined input does not. */
    public boolean hasAddress() {
        return address != NO_ADDRESS;
    }

    @Override
    public GameBoyBlock block() {
        return GameBoyBlock.CORE;
    }

    /** The problem {@code cause} of part {@code componentId}. */
    public static GameBoyCoreProblem of(String componentId, Cause cause, int address) {
        return new GameBoyCoreProblem(GameBoyBlock.CORE.key(componentId, cause), componentId, cause, address);
    }

    /** The problem {@code cause} of an input of part {@code componentId}: there is no address to give. */
    public static GameBoyCoreProblem ofInput(String componentId, Cause cause) {
        return of(componentId, cause, NO_ADDRESS);
    }
}
