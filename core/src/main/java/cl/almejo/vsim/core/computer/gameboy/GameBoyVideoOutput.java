package cl.almejo.vsim.core.computer.gameboy;

/**
 * What the video puts on its pins for one machine cycle (spec §5): eight pixels for the «Pantalla de píxeles» or none,
 * whether that write is the first of a frame (INI), the interrupt requests of the cycle (INT: bit 0 the frame, bit 1
 * the line), and the DMA (its pin, and the address it reads in this cycle or none).
 *
 * @param pixels         eight 2-bit tones, the leftmost in bits 15–14, or {@link #NONE}
 * @param pixelColumn    the screen column of the first of them, or {@link #NONE}
 * @param frameStart     whether this write goes to the screen's corner
 * @param interrupts     the requests of this cycle, a one-cycle pulse each
 * @param dmaActive      whether the DMA has the bus (the DMA pin)
 * @param dmaAddress     the address the DMA puts on A in this cycle, or {@link #NONE}
 * @param dmaReadsInside whether that address is the video's own (VRAM or OAM): it reads it inside, DI does not count
 */
public record GameBoyVideoOutput(int pixels, int pixelColumn, boolean frameStart, int interrupts, boolean dmaActive,
                                 int dmaAddress, boolean dmaReadsInside) {

    /** «None» for {@code pixels}, {@code pixelColumn} and {@code dmaAddress}. */
    public static final int NONE = -1;
    /** The bit of {@code interrupts} that asks for the frame interrupt (vertical blank). */
    public static final int FRAME_INTERRUPT = 0b01;
    /** The bit that asks for the line interrupt (STAT). */
    public static final int LINE_INTERRUPT = 0b10;
}
