package cl.almejo.vsim.core.computer.riscv;

import java.util.Objects;

/**
 * The control registers at one instant, as an immutable copy; {@link Rv32State#csr} reads any of them by its address,
 * as a program would.
 *
 * @param mode       what the program running may do
 * @param mstatus    the bits of {@code mstatus} that exist here (see {@link Rv32Csrs})
 * @param interrupts which interrupts are enabled and requested
 * @param handler    where the traps go
 * @param trap       what the last trap left
 * @param counters   the counters and who may read them
 */
public record Rv32MachineState(Mode mode, int mstatus, Interrupts interrupts, Handler handler, Trap trap,
                               Counters counters) {

    /** What a program may do. */
    public enum Mode {
        /** A program that may not touch the machine's registers. */
        USER,
        /** Everything: the mode after a reset and inside a handler. */
        MACHINE
    }

    /**
     * The interrupts, one bit each, as {@code mie} and {@code mip} hold them.
     *
     * @param enabled   {@code mie}
     * @param requested {@code mip}: the pins at the last edge
     */
    public record Interrupts(int enabled, int requested) {

        /** Whether the external interrupt (EXT) is requested. */
        public boolean externalRequested() {
            return (requested & Rv32Csrs.EXTERNAL) != 0;
        }

        /** Whether the timer's interrupt (TMR) is requested. */
        public boolean timerRequested() {
            return (requested & Rv32Csrs.TIMER) != 0;
        }

        /** Whether the software interrupt (SFT) is requested. */
        public boolean softwareRequested() {
            return (requested & Rv32Csrs.SOFTWARE) != 0;
        }
    }

    /**
     * Where the traps go.
     *
     * @param mtvec    the address of the handler, and in bit 0 whether each interrupt has its own
     * @param written  whether the program ever wrote {@code mtvec}: until then there is no handler
     * @param mscratch the register the handler has for itself
     */
    public record Handler(int mtvec, boolean written, int mscratch) {
    }

    /**
     * What the last trap left.
     *
     * @param mepc   where to go back to
     * @param mcause the cause (see {@link Rv32Cause})
     * @param mtval  the address or the instruction that was wrong, or 0
     */
    public record Trap(int mepc, int mcause, int mtval) {
    }

    /**
     * The counters.
     *
     * @param cycles       {@code mcycle}, its 64 bits
     * @param instructions {@code minstret}, its 64 bits
     * @param mcounteren   which ones a program in user mode may read
     */
    public record Counters(long cycles, long instructions, int mcounteren) {
    }

    public Rv32MachineState {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(interrupts, "interrupts");
        Objects.requireNonNull(handler, "handler");
        Objects.requireNonNull(trap, "trap");
        Objects.requireNonNull(counters, "counters");
    }

    /** Whether an enabled interrupt would be taken now: always in user mode, with MIE in machine mode. */
    public boolean interruptsAllowed() {
        return mode == Mode.USER || (mstatus & Rv32Csrs.MIE) != 0;
    }
}
