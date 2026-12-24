package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Cycle;

/** States of the «Sistema Game Boy» for the painter's and the inspector's tests, made by running the real engine. */
final class GameBoySystemSamples {

    static final int TMA = 0xFF06;
    static final int TAC = 0xFF07;
    static final int DIV = 0xFF04;
    static final int BUTTON_A = 0x10;

    private GameBoySystemSamples() {
    }

    /** A system reset without BIOS, running with {@code buttons} held on the gamepad's bus. */
    static GameBoySystemState resting(int buttons) {
        return new GameBoySystemState(reset().state(), buttons, false, false, false);
    }

    private static GameBoySystem reset() {
        GameBoySystem system = new GameBoySystem();
        system.reset(false);
        return system;
    }

    /**
     * TMA = C0 and TAC on at 262144 Hz, 100 idle cycles with flags 0, 1 and 2 requested, then the core acknowledges
     * flag 2 with A held, and a read of DIV is the last access: flags 0 and 1 pending, DIV 01, TIMA 1A.
     */
    static GameBoySystemState busy() {
        GameBoySystem system = reset();
        system.step(new Cycle(TMA, 0xC0, false, true, 0, 0));
        system.step(new Cycle(TAC, 0x05, false, true, 0, 0));
        system.requestInterrupts(0x07);
        for (int cycle = 0; cycle < 100; cycle++) {
            system.step(new Cycle(0, 0, false, false, 0, 0));
        }
        system.step(new Cycle(0, 0, false, false, 0x04, BUTTON_A));
        system.step(new Cycle(DIV, 0, true, false, 0, BUTTON_A));
        return new GameBoySystemState(system.state(), BUTTON_A, false, false, false);
    }

    /** {@code state} with its inputs' notes set. */
    static GameBoySystemState withNotes(GameBoySystemState state, boolean clock, boolean reset, boolean access) {
        return new GameBoySystemState(state.registers(), state.buttons(), clock, reset, access);
    }
}
