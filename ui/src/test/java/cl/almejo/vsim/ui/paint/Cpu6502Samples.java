package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.computer.w65c02.W65c02Access;
import cl.almejo.vsim.core.computer.w65c02.W65c02Bus;
import cl.almejo.vsim.core.computer.w65c02.W65c02Core;
import cl.almejo.vsim.core.computer.w65c02.W65c02Inputs;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;

import java.util.List;

/** States of the «CPU 6502 (W65C02S)» for the painter's tests, made by running the real core on a program at 8000. */
final class Cpu6502Samples {

    /** The seven cycles of the reset, before the program's first one. */
    static final int RESET = 7;
    /** LDX #$FF · TXS · LDA #$48 · STA $6000 · BRA $8008. */
    static final int[] PROGRAM = {0xA2, 0xFF, 0x9A, 0xA9, 0x48, 0x8D, 0x00, 0x60, 0x80, 0xFE};
    private static final int START = 0x8000;

    private Cpu6502Samples() {
    }

    /** The state after {@code cycles} cycles of {@code program}, the reset's among them, with what the last lit. */
    static Cpu6502State after(int cycles, int... program) {
        W65c02Core core = new W65c02Core();
        W65c02State before = core.state();
        for (int cycle = 0; cycle < cycles; cycle++) {
            before = core.state();
            core.cycle(new ProgramBus(program), W65c02Inputs.NONE);
        }
        W65c02State state = core.state();
        core.cycle(new ProgramBus(program), W65c02Inputs.NONE);
        W65c02Access next = core.lastAccess();
        return new Cpu6502State(state, Cpu6502State.changedBetween(before, state), next, false, false, false,
                List.of());
    }

    /** Stopped by a read nobody answers, at the program's first byte. */
    static Cpu6502State stopped() {
        return after(RESET + 1);
    }

    /** {@code state} held by RDY, with the bus let go and two inputs undefined: every note at once. */
    static Cpu6502State withEveryNote(Cpu6502State state) {
        return new Cpu6502State(state.state(), state.changed(), state.next(), true, true, true, List.of("RDY", "NMIB"));
    }

    /** The program at 8000 and its reset address; nobody answers past its end. */
    private record ProgramBus(int[] program) implements W65c02Bus {

        @Override
        public int read(int address) {
            if (address == 0xFFFC) {
                return START & 0xFF;
            }
            if (address == 0xFFFD) {
                return START >> Byte.SIZE;
            }
            int index = address - START;
            return index >= 0 && index < program.length ? program[index] : UNANSWERED;
        }

        @Override
        public void write(int address, int value) {
            // the painter only needs what the CPU did
        }
    }
}
