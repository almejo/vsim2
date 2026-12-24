package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.computer.riscv.Rv32Access;
import cl.almejo.vsim.core.computer.riscv.Rv32Bus;
import cl.almejo.vsim.core.computer.riscv.Rv32Core;
import cl.almejo.vsim.core.computer.riscv.Rv32Inputs;
import cl.almejo.vsim.core.computer.riscv.Rv32Options;
import cl.almejo.vsim.core.computer.riscv.Rv32State;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * States of the «CPU RISC-V» for the painter's and the inspector's tests, made by running the real processor on a
 * program in an array: what it writes can be read back, any other address past its end answers nothing.
 */
public final class RiscvCoreSamples {

    /** The program of the approved mockup: lui, li, lui, sb, sw, lw, two compressed and a jump to itself. */
    public static final int[] MOCKUP_PROGRAM = {0x00010137, 0x04800513, 0x100005B7, 0x00A58023, 0xFEA12E23,
        0xFFC12283, 0x00010505, 0x0000006F};

    /** wfi. */
    public static final int[] WAIT_PROGRAM = {0x10500073};
    /** ecall with no handler. */
    public static final int[] ECALL_PROGRAM = {0x00000073};

    private RiscvCoreSamples() {
    }

    /** The state after {@code clocks} of {@code program}, with what the last one changed lit. */
    public static RiscvCoreState after(int clocks, int... program) {
        return after(clocks, Rv32Inputs.NONE, program);
    }

    /** The same with the interrupt requests {@code last} at the last clock. */
    public static RiscvCoreState after(int clocks, Rv32Inputs last, int... program) {
        Rv32Core core = new Rv32Core(Rv32Options.defaults());
        ProgramBus bus = new ProgramBus(program, new HashMap<>());
        Rv32Access taken = null;
        int word = 0;
        int cycle = 0;
        int cycles = 0;
        int counter = 0;
        boolean allowed = false;
        for (int clock = 0; clock < clocks; clock++) {
            counter = core.pc();
            allowed = core.interruptsAllowed();
            taken = core.isStopped() ? null : core.access();
            word = taken != null && taken.kind() == Rv32Access.Kind.READ ? Rv32Bus.word(bus.read(taken.address())) : 0;
            core.step(bus, clock == clocks - 1 ? last : Rv32Inputs.NONE);
            if (core.beganAtLastEdge()) {
                cycle = 1;
                cycles = core.stage() == Rv32State.Stage.LOAD || core.stage() == Rv32State.Stage.STORE ? 2
                        : core.stage() == Rv32State.Stage.MODIFY ? 3 : 1;
            } else {
                cycle = cycle < cycles ? cycle + 1 : 0;
                cycles = cycle == 0 ? 0 : cycles;
            }
        }
        return new RiscvCoreState(core.state(), new RiscvCoreState.LastClock(Optional.ofNullable(taken), word, false,
                cycle, cycles, core.pc() != counter, core.interruptsAllowed() != allowed),
                RiscvCoreState.Undefined.NONE);
    }

    /** {@code state} with every input undefined. */
    public static RiscvCoreState withEveryWarning(RiscvCoreState state) {
        return new RiscvCoreState(state.state(), state.last(),
                new RiscvCoreState.Undefined(true, true, true, true, true));
    }

    /** Stopped: the first fetch had no answer. */
    public static RiscvCoreState unanswered() {
        return after(1);
    }

    /** Memory in an array and what was written; any other address is a read nobody answers. */
    private record ProgramBus(int[] program, Map<Integer, Integer> written) implements Rv32Bus {

        @Override
        public long read(int address) {
            int index = address >>> 2;
            if (written.containsKey(address)) {
                return Rv32Bus.answer(written.get(address), 0);
            }
            return index < program.length && index >= 0 ? Rv32Bus.answer(program[index], 0) : Rv32Bus.answer(0, 15);
        }

        @Override
        public void write(int address, int value, int mask) {
            written.put(address, value);
        }
    }
}
