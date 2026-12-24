package cl.almejo.vsim.core.computer.w65c02;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything the processor is at one instant, between two cycles, as an immutable copy: {@link W65c02Core#restore} of a
 * state taken in the middle of an instruction goes on exactly where it was («volver atrás»).
 *
 * @param registers       the registers
 * @param mode            running, waiting, stopped or stopped by a problem
 * @param problem         why it stopped by itself, empty when there is no problem
 * @param sequence        the instruction (or interrupt, or reset) in progress and how far it went
 * @param operands        what it has read and worked out so far
 * @param interrupts      the interrupts asked for and not served yet
 * @param lastAccess      the bus access of the last cycle
 * @param reservedAddress the address of the first reserved opcode run since the reset, {@link #NO_ADDRESS} when none:
 *                        a warning, not a stop
 */
public record W65c02State(Registers registers, Mode mode, Optional<W65c02Problem> problem, Sequence sequence,
                          Operands operands, Interrupts interrupts, W65c02Access lastAccess, int reservedAddress) {

    /** A {@code reservedAddress} that means «none». */
    public static final int NO_ADDRESS = -1;

    /**
     * The registers.
     *
     * @param a      the accumulator, 0–255
     * @param x      the index register X
     * @param y      the index register Y
     * @param s      the stack pointer: the stack is at 0100 + S
     * @param pc     the program counter, 0–FFFF
     * @param status the flags the chip keeps ({@link W65c02Flags}); bit 5 and B are always 0 here
     */
    public record Registers(int a, int x, int y, int s, int pc, int status) {

        /** Whether the flag of {@code mask} (one of {@link W65c02Flags}) is 1. */
        public boolean flag(int mask) {
            return W65c02Flags.isSet(status, mask);
        }
    }

    /** What the processor is doing. */
    public enum Mode {
        /** Running instructions. */
        RUNNING,
        /** After WAI: waiting for an interrupt, reading the same address over and over. */
        WAITING,
        /** After STP: only a reset starts it again. */
        STOPPED,
        /** Stopped by a {@link W65c02Problem} until a reset. */
        STOPPED_BY_PROBLEM
    }

    /** What a sequence of cycles is. */
    public enum Kind {
        INSTRUCTION,
        /** The seven cycles after RESB goes back to 1. */
        RESET,
        /** The seven cycles that serve IRQB. */
        INTERRUPT,
        /** The seven cycles that serve NMIB. */
        NON_MASKABLE_INTERRUPT
    }

    /**
     * The sequence in progress. {@code cycle} is the cycle of it done last (1 is the opcode's fetch) out of
     * {@code cycles}, so the part shows «2/4»; {@code cycles} grows when a branch is taken or a page is crossed.
     *
     * @param kind    an instruction, an interrupt or the reset
     * @param address where the instruction starts; for the others, the PC they found
     * @param opcode  its opcode, 0 when it is not an instruction
     * @param cycle   the cycle done last, 1-based; 0 before the first one
     * @param cycles  how many cycles it takes, as far as is known
     * @param pending the steps left to do
     */
    public record Sequence(Kind kind, int address, int opcode, int cycle, int cycles, List<W65c02Step> pending) {

        public Sequence {
            Objects.requireNonNull(kind, "kind");
            pending = List.copyOf(pending);
        }
    }

    /**
     * What the instruction has read and worked out so far.
     *
     * @param first        the byte after the opcode, {@link #NOT_READ} before its cycle
     * @param second       the next one, {@link #NOT_READ} before its cycle
     * @param address      the address the instruction works on, as far as it is put together
     * @param addressBytes how many bytes of it are known: 0 none, 1 the low one, 2 whole
     * @param data         the byte kept from one cycle to the next (half a pointer, or the one to change)
     * @param crossed      whether the index or the branch took the address to another page
     * @param taken        whether the branch jumps
     */
    public record Operands(int first, int second, int address, int addressBytes, int data, boolean crossed,
                           boolean taken) {

        /** An operand before its cycle. */
        public static final int NOT_READ = -1;

        /** Nothing read yet. */
        static final Operands NONE = new Operands(NOT_READ, NOT_READ, 0, 0, 0, false, false);
    }

    /**
     * The interrupts seen. The chip looks at them in every cycle and, at an instruction's end, goes by what it saw one
     * cycle before the last: that is why an interrupt waits one more instruction after CLI.
     *
     * @param nonMaskablePending NMIB fell and was not served yet
     * @param seenLastCycle      an interrupt was to be served, as seen in the last cycle
     * @param seenBefore         the same, in the cycle before the last
     */
    public record Interrupts(boolean nonMaskablePending, boolean seenLastCycle, boolean seenBefore) {

        static final Interrupts NONE = new Interrupts(false, false, false);
    }

    public W65c02State {
        Objects.requireNonNull(registers, "registers");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(problem, "problem");
        Objects.requireNonNull(sequence, "sequence");
        Objects.requireNonNull(operands, "operands");
        Objects.requireNonNull(interrupts, "interrupts");
        Objects.requireNonNull(lastAccess, "lastAccess");
    }

    /** Whether the next cycle begins an instruction or an interrupt. */
    public boolean isBetweenInstructions() {
        return sequence.pending().isEmpty();
    }
}
