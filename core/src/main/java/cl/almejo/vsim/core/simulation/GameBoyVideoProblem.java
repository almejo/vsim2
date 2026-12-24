package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * A warning of a «Video Game Boy» in the Problemas list (spec 2026-12-21-video-y-sistema §5): the first access the
 * processor made while the video blocked it, a DMA byte nobody answered or that came undefined, the screen turned off
 * outside vertical blank. Each cause is shown once per run, with the address of its first time, until RST. They are
 * all warnings: the video goes on. {@code netId} is no net: a stable key of the part and the cause.
 *
 * @param netId       {@code game-boy-video:<componentId>:<cause>}
 * @param componentId the part
 * @param cause       what happened
 * @param address     the address it happened at
 */
public record GameBoyVideoProblem(String netId, String componentId, Cause cause, int address)
        implements GameBoyPartProblem {

    /** The start of every problem's key. */
    public static final String PREFIX = GameBoyBlock.VIDEO.prefix();

    /** What happened. */
    public enum Cause {
        /** The processor read (FF) or wrote (lost) the VRAM in mode 3, or the OAM in modes 2 and 3 or during DMA. */
        BLOCKED_ACCESS,
        /** The DMA read an address nobody answered (DI in Z): it stored FF. */
        DMA_UNANSWERED,
        /** The DMA read DI in conflict or undefined: it stored FF. */
        DMA_UNDEFINED,
        /** LCDC bit 7 went to 0 outside vertical blank: it works here, but may damage the real hardware. */
        SCREEN_OFF_OUTSIDE_VERTICAL_BLANK
    }

    public GameBoyVideoProblem {
        Objects.requireNonNull(netId, "netId");
        Objects.requireNonNull(componentId, "componentId");
        Objects.requireNonNull(cause, "cause");
    }

    /** Every one is a warning: the video goes on as the console does. */
    public boolean isWarning() {
        return true;
    }

    @Override
    public GameBoyBlock block() {
        return GameBoyBlock.VIDEO;
    }

    /** The problem {@code cause} of part {@code componentId}, first seen at {@code address}. */
    public static GameBoyVideoProblem of(String componentId, Cause cause, int address) {
        return new GameBoyVideoProblem(GameBoyBlock.VIDEO.key(componentId, cause), componentId, cause, address);
    }
}
