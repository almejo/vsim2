package cl.almejo.vsim.core.computer.gameboy;

import java.util.Objects;

/**
 * The last thing the video did on its pins, for its face («RD FF44 → 57», «DMA C05A → FE5A», «escribe columna 64»):
 * the processor's read or write (or the one it blocked), a byte the DMA copied, eight pixels sent, or the frame
 * interrupt. Immutable.
 *
 * @param kind    what it was
 * @param address the processor's address, the DMA's source, or the screen column of the pixels
 * @param value   the byte read, written or copied (0 for the pixels and the interrupt)
 * @param target  where the DMA put it (FE00–FE9F); 0 for the rest
 */
public record GameBoyVideoEvent(Kind kind, int address, int value, int target) {

    /** Nothing yet. */
    public static final GameBoyVideoEvent NONE = new GameBoyVideoEvent(Kind.NONE, 0, 0, 0);

    /** What the video did. */
    public enum Kind { NONE, READ, WRITE, BLOCKED_READ, BLOCKED_WRITE, DMA_COPY, PIXELS, FRAME }

    public GameBoyVideoEvent {
        Objects.requireNonNull(kind, "kind");
    }

    public static GameBoyVideoEvent of(Kind kind, int address, int value) {
        return new GameBoyVideoEvent(kind, address, value, 0);
    }
}
