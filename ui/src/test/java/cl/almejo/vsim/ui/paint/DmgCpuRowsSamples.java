package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;

/**
 * A «DMG-CPU» state with something to recognise in each block, made by running the real engines: 3C in the high RAM at
 * FF85 (core), SCX = 5A (video), TIMA 1A and TMA C0 (system) and NR13 = 4D (sound).
 */
public final class DmgCpuRowsSamples {

    private DmgCpuRowsSamples() {
    }

    /** The four blocks in the middle of something. */
    public static DmgCpuState playing() {
        GameBoyVideo video = new GameBoyVideo();
        video.write(0xFF43, 0x5A);
        GameBoySound sound = new GameBoySound();
        sound.write(0xFF26, 0x80);
        sound.write(0xFF13, 0x4D);
        return new DmgCpuState(GameBoyCoreSamples.afterInside(8, GameBoyCoreSamples.HIGH_RAM_PROGRAM),
                new GameBoyVideoPartState(GameBoyVideoEvent.NONE, 0, video.state()), GameBoySystemSamples.busy(),
                new GameBoySoundState(sound.state(), false, false, false, false));
    }
}
