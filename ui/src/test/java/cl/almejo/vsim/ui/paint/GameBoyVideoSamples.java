package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;

/** «Video Game Boy» states made by running the real video, as the mockup's moments. */
public final class GameBoyVideoSamples {

    private GameBoyVideoSamples() {
    }

    /** The video with its screen on, {@code cycles} machine cycles from the start of line 0, with {@code last}. */
    public static GameBoyVideoPartState after(int cycles, GameBoyVideoEvent last) {
        GameBoyVideo video = new GameBoyVideo();
        video.write(0xFF40, 0x00);
        video.write(0xFF40, 0x91);
        int interrupts = 0;
        for (int cycle = 0; cycle < cycles; cycle++) {
            interrupts = video.step(0).interrupts();
        }
        return new GameBoyVideoPartState(last, interrupts, video.state());
    }

    /** Line 87, in its mode 0, after the core read LY («RD FF44 → 57»). */
    public static GameBoyVideoPartState readingLy() {
        return after(87 * GameBoyVideo.CYCLES_PER_LINE + 80, GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.READ,
                0xFF44, 0x57));
    }

    /** In the middle of a DMA from C000: 90 bytes copied. */
    public static GameBoyVideoPartState copying() {
        GameBoyVideo video = new GameBoyVideo();
        video.write(0xFF46, 0xC0);
        for (int cycle = 0; cycle < 92; cycle++) { // hand over, put out C000, then 90 copies
            video.step(0x42);
        }
        return new GameBoyVideoPartState(new GameBoyVideoEvent(GameBoyVideoEvent.Kind.DMA_COPY, 0xC059, 0x42,
                0xFE59), 0, video.state());
    }

    /** The screen turned off. */
    public static GameBoyVideoPartState off() {
        GameBoyVideo video = new GameBoyVideo();
        video.write(0xFF40, 0x00);
        return new GameBoyVideoPartState(GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.WRITE, 0xFF40, 0x00), 0,
                video.state());
    }
}
