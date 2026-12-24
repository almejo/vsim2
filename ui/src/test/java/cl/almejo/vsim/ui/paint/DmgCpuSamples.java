package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySoundState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;

/** «DMG-CPU» states made by running the real machines, block by block. */
final class DmgCpuSamples {

    /** CALL NZ,FFFF: six cycles, the longest dots, with the longest kind of name. */
    static final int[] LONG_INSTRUCTION = {0x31, 0xFE, 0xFF, 0xC4, 0xFF, 0xFF};

    private DmgCpuSamples() {
    }

    static GameBoySoundState playing() {
        GameBoySound sound = new GameBoySound();
        sound.write(0xFF26, 0x80);
        sound.write(0xFF25, 0xFF);
        sound.write(0xFF24, 0x77);
        for (int register : new int[] {0xFF12, 0xFF17, 0xFF21}) {
            sound.write(register, 0xF0);
        }
        sound.write(0xFF1A, 0x80);
        sound.write(0xFF1C, 0x20);
        for (int register : new int[] {0xFF14, 0xFF19, 0xFF1E, 0xFF23}) {
            sound.write(register, 0x87);
        }
        for (int cycle = 0; cycle < 50_000; cycle++) {
            sound.step();
        }
        return new GameBoySoundState(sound.state(), false, false, false, false);
    }

    /** A chip running its program: a core with high RAM inside, the video drawing, the timer busy and sound. */
    static DmgCpuState running() {
        return state(GameBoyCoreSamples.afterInside(12, GameBoyCoreSamples.MOCKUP_PROGRAM),
                GameBoyVideoSamples.readingLy(), GameBoySystemSamples.busy(), playing());
    }

    static DmgCpuState state(GameBoyCoreState core, GameBoyVideoPartState video, GameBoySystemState system,
                             GameBoySoundState sound) {
        return new DmgCpuState(core, video, system, sound);
    }

    /** Every note at once: the longest instruction, undefined inputs, a lost access, all the buttons held. */
    static DmgCpuState everyNote() {
        GameBoyCoreState core = GameBoyCoreSamples.afterInside(7, LONG_INSTRUCTION);
        GameBoyCoreState lost = GameBoyCoreSamples.withDmaWarnings(core, 0xC000);
        GameBoySystemState system = GameBoySystemSamples.busy();
        return state(new GameBoyCoreState(lost.state(), core.changed(), core.next(), true, true, false, true, false),
                GameBoyVideoSamples.copying(),
                GameBoySystemSamples.withNotes(new GameBoySystemState(system.registers(), 0xFF, false, false, false),
                        true, true, false),
                new GameBoySoundState(playing().sound(), true, true, false, false));
    }

    static DmgCpuState stopped() {
        DmgCpuState running = running();
        return state(GameBoyCoreSamples.stopped(), running.video(), running.system(), running.sound());
    }
}
