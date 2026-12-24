package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * A warning of a «Sistema Game Boy» in the Problemas list: an input it reads is not a 0 or a 1 (the clock, RST, or the
 * address and strobes of an access). It is shown while it lasts; the system goes on as if nothing came (no edge, no
 * reset, no access). A bus the core let go for the DMA (RD and WR in Z) is no access and no problem. {@code netId} is
 * no net: a stable key of the part and the cause, so the list keeps its place across refreshes.
 *
 * @param netId       {@code game-boy-system:<componentId>:<cause>}
 * @param componentId the part
 * @param cause       which input
 */
public record GameBoySystemProblem(String netId, String componentId, Cause cause)
        implements GameBoyPartProblem {

    /** The start of every problem's key. */
    public static final String PREFIX = GameBoyBlock.SYSTEM.prefix();

    /** Which input is not a 0 or a 1. */
    public enum Cause {
        /** CLK is driven Z or in conflict, so there is no edge. */
        UNDEFINED_CLOCK,
        /** RST was not a 0 or a 1 at the last edge: it did not reset. */
        UNDEFINED_RESET,
        /** RD or WR was undefined or in conflict, or A was while one of them asked for an access: none was made. */
        UNDEFINED_ACCESS
    }

    public GameBoySystemProblem {
        Objects.requireNonNull(netId, "netId");
        Objects.requireNonNull(componentId, "componentId");
        Objects.requireNonNull(cause, "cause");
    }

    /** Every one is a warning: the system goes on. */
    public boolean isWarning() {
        return true;
    }

    @Override
    public GameBoyBlock block() {
        return GameBoyBlock.SYSTEM;
    }

    /** The problem {@code cause} of part {@code componentId}. */
    public static GameBoySystemProblem of(String componentId, Cause cause) {
        return new GameBoySystemProblem(GameBoyBlock.SYSTEM.key(componentId, cause), componentId, cause);
    }
}
