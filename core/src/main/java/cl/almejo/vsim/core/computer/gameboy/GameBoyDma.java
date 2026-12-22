package cl.almejo.vsim.core.computer.gameboy;

import java.util.Objects;

/**
 * Where the sprite DMA is (spec §3, §5): a write to FF46 asks for it; at the next cycle the video raises DMA and leaves
 * A free one cycle, so the core can let go of the bus before anyone else drives it; then it puts the 160 addresses
 * {@code source}00–{@code source}9F on A, one per cycle, and stores the byte DI brings in the OAM at the next edge.
 * Then it lowers DMA. Immutable.
 *
 * @param phase  where it is
 * @param source the high byte of the first address (FF46's value)
 * @param copied the bytes already in the OAM, 0–160
 */
public record GameBoyDma(Phase phase, int source, int copied) {

    /** The bytes one DMA copies: the whole OAM. */
    public static final int LENGTH = 160;
    /** No DMA. */
    public static final GameBoyDma IDLE = new GameBoyDma(Phase.IDLE, 0, 0);

    private static final int PAGE_SHIFT = 8;

    /** Where a DMA is. */
    public enum Phase {
        /** No DMA. */
        IDLE,
        /** FF46 was written at this edge; the next cycle hands the bus over. */
        REQUESTED,
        /** DMA is 1 and A is still free: the core lets go of the bus. */
        HANDING_OVER,
        /** The DMA drives A and copies. */
        COPYING
    }

    public GameBoyDma {
        Objects.requireNonNull(phase, "phase");
        if (copied < 0 || copied > LENGTH) {
            throw new IllegalArgumentException("copied: " + copied);
        }
    }

    /** A DMA from {@code source}00, asked for now. */
    static GameBoyDma requested(int source) {
        return new GameBoyDma(Phase.REQUESTED, source, 0);
    }

    /** Whether the DMA has the bus (the DMA pin is 1) and the OAM is blocked. */
    public boolean isActive() {
        return phase == Phase.HANDING_OVER || phase == Phase.COPYING;
    }

    /** The address the DMA reads in this cycle. Only while {@link Phase#COPYING}. */
    public int address() {
        return (source << PAGE_SHIFT) + copied;
    }

    /** One more byte stored; the last one ends it. */
    GameBoyDma afterCopy() {
        return copied + 1 == LENGTH ? IDLE : new GameBoyDma(Phase.COPYING, source, copied + 1);
    }

    /** The next cycle's phase when no byte was copied at this edge: asked → handing over → copying. */
    GameBoyDma advanced() {
        return switch (phase) {
            case REQUESTED -> new GameBoyDma(Phase.HANDING_OVER, source, copied);
            case HANDING_OVER -> new GameBoyDma(Phase.COPYING, source, copied);
            case IDLE, COPYING -> this;
        };
    }
}
