package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.computer.sm83.Sm83State;

/**
 * States of the «Núcleo Game Boy (SM83)» for the painter's and the inspector's tests, made by running the real core on
 * a program in an array (nothing past its end answers).
 */
final class GameBoyCoreSamples {

    /** LD SP,FFFE · LD A,48 · CP 48 · CALL 0010: the program of the approved mockup. */
    static final int[] MOCKUP_PROGRAM = {0x31, 0xFE, 0xFF, 0x3E, 0x48, 0xFE, 0x48, 0xCD, 0x10, 0x00};

    private GameBoyCoreSamples() {
    }

    /** LD A,3C · LDH (85),A · LDH A,(85): the last two accesses are inside a core with «RAM alta interna». */
    static final int[] HIGH_RAM_PROGRAM = {0x3E, 0x3C, 0xE0, 0x85, 0xF0, 0x85};

    /** The state after {@code cycles} machine cycles of {@code program}, with what the last one changed lit. */
    static GameBoyCoreState after(int cycles, int... program) {
        return after(Sm83Options.defaults(), cycles, program);
    }

    /** The same on a core with its high RAM inside. */
    static GameBoyCoreState afterInside(int cycles, int... program) {
        return after(new Sm83Options(0, Sm83Options.StartRegisters.ZERO, false, true), cycles, program);
    }

    /** {@code state} while the video's DMA owns the bus. */
    static GameBoyCoreState released(GameBoyCoreState state) {
        return new GameBoyCoreState(state.state(), state.changed(), state.next(), false, false, false, true, false);
    }

    /** {@code state} with the first access lost during DMA at {@code address} and DMA read as undefined. */
    static GameBoyCoreState withDmaWarnings(GameBoyCoreState state, int address) {
        Sm83State lost = new Sm83State(state.state().registers(), state.state().ime(), state.state().mode(),
                state.state().problem(), state.state().instruction(), state.state().progress(),
                state.state().highRam(), address);
        return new GameBoyCoreState(lost, state.changed(), state.next(), false, false, false, false, true);
    }

    private static GameBoyCoreState after(Sm83Options options, int cycles, int... program) {
        Sm83Core core = new Sm83Core(options);
        Sm83State before = core.state();
        for (int cycle = 0; cycle < cycles; cycle++) {
            before = core.state();
            core.cycle(new ProgramBus(program), 0);
        }
        int changed = GameBoyCoreState.changedBetween(before, core.state());
        return new GameBoyCoreState(core.state(), changed, nextAccess(core, program), false, false, false);
    }

    /** The state after {@code cycles} cycles with nothing to read: it stopped, unanswered, at address 0. */
    static GameBoyCoreState stopped() {
        return after(1);
    }

    /** What the pins would announce now: the access of the next cycle, found on a probe that is taken back. */
    private static Sm83Access nextAccess(Sm83Core core, int[] program) {
        Sm83State committed = core.state();
        core.cycle(new ProgramBus(program), 0);
        Sm83Access next = core.lastAccess();
        core.restore(committed);
        return next;
    }

    /** Memory in an array; an address past its end is a read nobody answers. */
    private record ProgramBus(int[] program) implements Sm83Bus {

        @Override
        public int read(int address) {
            return address < program.length ? program[address] : UNANSWERED;
        }

        @Override
        public void write(int address, int value) {
            // writes go nowhere: the painter only needs the registers
        }
    }
}
