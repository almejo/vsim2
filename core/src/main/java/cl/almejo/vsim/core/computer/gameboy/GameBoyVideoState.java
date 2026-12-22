package cl.almejo.vsim.core.computer.gameboy;

import java.util.Objects;

/**
 * Everything the video keeps, at one instant: what {@link GameBoyVideo#restore} needs to go on exactly as it would
 * have, and what the part's face and inspector show. Immutable: the VRAM and the OAM are photos that share their pages
 * with the video until it writes them.
 *
 * @param registers  FF40–FF4B as written
 * @param line       LY, 0–153
 * @param cycle      the machine cycle of the line, 0–113, or {@link GameBoyVideo#NOT_STARTED} with the screen off or
 *                   just turned on
 * @param windowLine the window's own line counter
 * @param statLine   the OR of the line interrupt's sources at the last cycle (a request is its rising edge)
 * @param dma        where the sprite DMA is
 * @param linePixels the line being sent to the screen
 * @param vram       8000–9FFF
 * @param oam        FE00–FE9F
 */
public record GameBoyVideoState(GameBoyVideoRegisters registers, int line, int cycle, int windowLine, boolean statLine,
                                GameBoyDma dma, GameBoyLinePixels linePixels, SharedBytes.Photo vram,
                                SharedBytes.Photo oam) {

    public GameBoyVideoState {
        Objects.requireNonNull(registers, "registers");
        Objects.requireNonNull(dma, "dma");
        Objects.requireNonNull(linePixels, "linePixels");
        Objects.requireNonNull(vram, "vram");
        Objects.requireNonNull(oam, "oam");
    }

    /** Whether LCDC bit 7 is on. */
    public boolean screenOn() {
        return registers.has(GameBoyVideoRegisters.LCD_ON);
    }

    /** What the processor reads at register {@code address} (FF40–FF4B) in this state. */
    public int register(int address) {
        return registers.read(address, line, mode());
    }

    /** The mode of the cycle this state is in. */
    public GameBoyVideoMode mode() {
        return GameBoyVideo.modeOf(screenOn(), line, cycle);
    }
}
