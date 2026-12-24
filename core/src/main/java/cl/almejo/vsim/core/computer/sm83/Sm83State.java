package cl.almejo.vsim.core.computer.sm83;

import java.util.Objects;

/**
 * Everything the processor is at one instant, between two machine cycles, as an immutable copy: the registers, the
 * mode, the instruction in progress and how far it went. {@link Sm83Core#restore} of a state taken in the middle of an
 * instruction goes on exactly where it was («volver atrás»), so the private progress is here too.
 *
 * <p>While an interrupt is served (five cycles) the instruction's {@code opcode} is 0 and {@link #servedInterrupt()}
 * says which one.
 *
 * @param registers   the registers
 * @param ime         whether interrupts are enabled (the IME flag)
 * @param mode        running, halted, stopped or stopped by a problem
 * @param problem     why it stopped, or {@code null} when there is no problem
 * @param instruction the instruction in progress and how far it went
 * @param progress    the private progress needed to resume in the middle of an instruction
 * @param highRam     the high RAM and IE inside, {@code null} when the core has none («RAM alta interna» off)
 * @param busDuringDmaAddress the address of the first access that needed the bus during DMA and was lost («Leer FF»),
 *                    {@link #NO_ADDRESS} when none: a warning, not a stop
 */
public record Sm83State(Registers registers, boolean ime, Mode mode, Sm83Problem problem, Instruction instruction,
                        Progress progress, Sm83HighRam highRam, int busDuringDmaAddress) {

    /** A {@code busDuringDmaAddress} that means «none». */
    public static final int NO_ADDRESS = -1;

    /**
     * The registers.
     *
     * @param a  the accumulator, 0–255
     * @param f  the flags Z N H C in bits 7–4 (see {@link Sm83Flags}); the low four bits are always 0
     * @param b  register B
     * @param c  register C
     * @param d  register D
     * @param e  register E
     * @param h  register H
     * @param l  register L
     * @param sp the stack pointer, 0–FFFF
     * @param pc the program counter, 0–FFFF
     */
    public record Registers(int a, int f, int b, int c, int d, int e, int h, int l, int sp, int pc) {

        /** Whether the flag of {@code mask} (one of {@link Sm83Flags}) is 1. */
        public boolean flag(int mask) {
            return Sm83Flags.isSet(f, mask);
        }
    }

    /**
     * The instruction in progress. {@code cycle} is the cycle of the instruction the last machine cycle did (1 is the
     * opcode's fetch) out of {@code cycles}, so the part shows «2/2»; both are 0 after a reset, before the first
     * cycle.
     *
     * @param address  where the instruction starts
     * @param opcode   its opcode; with {@code prefixed}, the byte after CB
     * @param prefixed whether it is one of the CB instructions
     * @param cycle    the cycle of the instruction done last, 1-based; 0 before the first cycle
     * @param cycles   how many cycles the instruction takes (a taken condition counts)
     */
    public record Instruction(int address, int opcode, boolean prefixed, int cycle, int cycles) {
    }

    /** What the processor is doing. */
    public enum Mode {
        /** Running instructions. */
        RUNNING,
        /** After HALT: waiting, without touching the bus, until an interrupt is asked for. */
        HALTED,
        /** After STOP: waiting until IRQ bit 4 (the buttons) or a reset. */
        STOPPED,
        /** Stopped by a {@link Sm83Problem} until a reset. */
        STOPPED_BY_PROBLEM
    }

    /**
     * The part of the state only the core reads: what it has read so far in the instruction and the flags that act
     * later.
     *
     * @param imeScheduled    EI was run: interrupts are enabled after the next instruction
     * @param haltBug         HALT met an interrupt with IME off: the next opcode is read twice
     * @param operand1        the first byte read after the opcode (or popped), -1 when not read yet
     * @param operand2        the second one, -1 when not read yet
     * @param data            the byte read from memory that a read-modify-write instruction writes back
     * @param servedInterrupt the bit (1, 2, 4, 8 or 16) of the interrupt being served, 0 when none
     * @param lastAccess      the bus access of the last cycle
     * @param interruptTaken  the bit of the interrupt the last cycle took (for IACK), 0 when none
     */
    public record Progress(boolean imeScheduled, boolean haltBug, int operand1, int operand2, int data,
                           int servedInterrupt, Sm83Access lastAccess, int interruptTaken) {

        public Progress {
            Objects.requireNonNull(lastAccess, "lastAccess");
        }
    }

    /** A state without high RAM and without a lost access. */
    public Sm83State(Registers registers, boolean ime, Mode mode, Sm83Problem problem, Instruction instruction,
                     Progress progress) {
        this(registers, ime, mode, problem, instruction, progress, null, NO_ADDRESS);
    }

    public Sm83State {
        Objects.requireNonNull(registers, "registers");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(instruction, "instruction");
        Objects.requireNonNull(progress, "progress");
    }

    /** The bit of the interrupt whose five cycles are running (1, 2, 4, 8 or 16), 0 when none. */
    public int servedInterrupt() {
        return progress.servedInterrupt();
    }
}
