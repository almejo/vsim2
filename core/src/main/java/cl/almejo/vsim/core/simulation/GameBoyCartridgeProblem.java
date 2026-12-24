package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * A warning of a «Cartucho Game Boy» in the Problemas list: an input it reads is not a 0 or a 1 (as the system's), or
 * its image is not what a cartridge needs (none, shorter than its header says, a controller this version does not
 * know). The part goes on answering as it can. {@code netId} is no net: a stable key of the part and the cause.
 *
 * @param netId       {@code game-boy-cartridge:<componentId>:<cause>}
 * @param componentId the part
 * @param cause       what is wrong
 */
public record GameBoyCartridgeProblem(String netId, String componentId, Cause cause)
        implements GameBoyPartProblem {

    /** The start of every problem's key. */
    public static final String PREFIX = GameBoyBlock.CARTRIDGE.prefix();

    /** What is wrong. */
    public enum Cause {
        /** CLK is driven Z or in conflict, so there is no edge. */
        UNDEFINED_CLOCK,
        /** RST was not a 0 or a 1 at the last edge: it did not reset. */
        UNDEFINED_RESET,
        /** RD or WR was undefined or in conflict, or A was while one of them asked for an access: none was made. */
        UNDEFINED_ACCESS,
        /** The header's controller is one this version does not know: the part answers as a plain 32 KB ROM. */
        UNSUPPORTED_CONTROLLER,
        /** The image ends well before the size its header gives. */
        SHORTER_THAN_HEADER,
        /** No ROM image is loaded: every read gives FF. */
        NO_IMAGE
    }

    public GameBoyCartridgeProblem {
        Objects.requireNonNull(netId, "netId");
        Objects.requireNonNull(componentId, "componentId");
        Objects.requireNonNull(cause, "cause");
    }

    /** Every one is a warning: the part goes on. */
    public boolean isWarning() {
        return true;
    }

    @Override
    public GameBoyBlock block() {
        return GameBoyBlock.CARTRIDGE;
    }

    /** The problem {@code cause} of part {@code componentId}. */
    public static GameBoyCartridgeProblem of(String componentId, Cause cause) {
        return new GameBoyCartridgeProblem(GameBoyBlock.CARTRIDGE.key(componentId, cause), componentId, cause);
    }
}
