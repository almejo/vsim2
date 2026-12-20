package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState.Register;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.computer.sm83.Sm83State;

import java.util.List;

/**
 * States of the «Núcleo Game Boy (SM83)» for the painter's and the inspector's tests, made by running the real core on
 * a program in an array (nothing past its end answers).
 */
final class GameBoyCoreSamples {

    /** LD SP,FFFE · LD A,48 · CP 48 · CALL 0010: the program of the approved mockup. */
    static final int[] MOCKUP_PROGRAM = {0x31, 0xFE, 0xFF, 0x3E, 0x48, 0xFE, 0x48, 0xCD, 0x10, 0x00};

    private GameBoyCoreSamples() {
    }

    /** The state after {@code cycles} machine cycles of {@code program}, with what the last one changed lit. */
    static GameBoyCoreState after(int cycles, int... program) {
        Sm83Core core = new Sm83Core(Sm83Options.defaults());
        Sm83State before = core.state();
        for (int cycle = 0; cycle < cycles; cycle++) {
            before = core.state();
            core.cycle(new ProgramBus(program), 0);
        }
        return new GameBoyCoreState(core.state(), changedBetween(before, core.state()), nextAccess(core, program),
                false, false, false);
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

    private static int changedBetween(Sm83State before, Sm83State after) {
        List<Boolean> changed = List.of(before.a() != after.a(), before.f() != after.f(), before.b() != after.b(),
                before.c() != after.c(), before.d() != after.d(), before.e() != after.e(), before.h() != after.h(),
                before.l() != after.l(), before.pc() != after.pc(), before.sp() != after.sp(),
                ((before.f() ^ after.f()) & 0x80) != 0, ((before.f() ^ after.f()) & 0x40) != 0,
                ((before.f() ^ after.f()) & 0x20) != 0, ((before.f() ^ after.f()) & 0x10) != 0);
        int mask = 0;
        for (Register register : Register.values()) {
            mask |= changed.get(register.ordinal()) ? 1 << register.ordinal() : 0;
        }
        return mask;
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
