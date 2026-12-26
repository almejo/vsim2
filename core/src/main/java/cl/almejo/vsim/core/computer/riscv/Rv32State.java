package cl.almejo.vsim.core.computer.riscv;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Everything the processor is at one instant, between two clock edges, as an immutable copy.
 * {@link Rv32Core#restore} of a state taken anywhere, in the middle of a load or of an atomic operation too, goes on
 * exactly where it was («volver atrás»).
 *
 * @param registers   the 32 registers
 * @param pc          the address of the instruction in progress or, between instructions, of the next one
 * @param stage       what the next edge does
 * @param instruction the last instruction that began (it is in progress in the stages of the memory)
 * @param access      what the processor shows on the bus
 * @param progress    what the last edge did and what is kept for later
 * @param machine     the mode and the control registers
 * @param problem     why it stopped, only in the stage {@code STOPPED}
 */
public record Rv32State(Rv32Registers registers, int pc, Stage stage, Instruction instruction, Rv32Access access,
                        Progress progress, Rv32MachineState machine, Optional<Rv32Problem> problem) {

    /** A {@link Progress#keptHalf()} that means «none». */
    public static final int NO_HALF = -1;
    /** A {@link Progress#reservation()} that means «none». */
    public static final long NO_RESERVATION = -1;

    /** What the next clock edge does. */
    public enum Stage {
        /** Takes a word of the program, or the half kept from the last one, and runs the instruction. */
        FETCH,
        /** Takes the word of a load and ends it. */
        LOAD,
        /** Takes the word an AMO changes and shows the write. */
        MODIFY,
        /** Ends a store, an SC or the write of an AMO. */
        STORE,
        /** After WFI: waits, with nothing on the bus, until an enabled interrupt is requested. */
        WAITING,
        /** Nothing: a problem stopped the processor until a reset. */
        STOPPED
    }

    /**
     * An instruction as it is in the memory, or the interrupt taken in the place of one.
     *
     * @param address where it starts
     * @param bits    its 16 or 32 bits; 0 with {@code NONE}; the cause with {@code INTERRUPT} (see {@link Rv32Cause})
     * @param form    how long it is
     */
    public record Instruction(int address, int bits, Form form) {

        /** How long an instruction is, or why there is none. */
        public enum Form {
            /** No instruction: nothing ran since the reset, or the word of this one could not be read. */
            NONE,
            /** 16 bits. */
            COMPRESSED,
            /** 32 bits. */
            FULL,
            /** The edge took an interrupt: the instruction at that address did not run. */
            INTERRUPT
        }

        public Instruction {
            Objects.requireNonNull(form, "form");
        }
    }

    /**
     * What the last edge did, and what the processor keeps for later.
     *
     * @param begun           how many instructions have begun since the reset, an interrupt taken counting as one
     * @param beganAtLastEdge whether the last edge began one
     * @param changedRegister the register the last edge wrote, 0 when none: an edge writes one at most
     * @param keptHalf        the half word at {@code pc} already read with the word before it, or {@link #NO_HALF}
     * @param reservation     the address LR reserved (without sign), or {@link #NO_RESERVATION}
     */
    public record Progress(long begun, boolean beganAtLastEdge, int changedRegister, int keptHalf,
                           long reservation) {
    }

    public Rv32State {
        Objects.requireNonNull(registers, "registers");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(instruction, "instruction");
        Objects.requireNonNull(access, "access");
        Objects.requireNonNull(progress, "progress");
        Objects.requireNonNull(machine, "machine");
        Objects.requireNonNull(problem, "problem");
    }

    /** Whether a problem stopped the processor: it does nothing until a reset. */
    public boolean isStopped() {
        return problem.isPresent();
    }

    /** What a program would read now in the control register at {@code address}, empty when it does not exist. */
    public OptionalInt csr(int address) {
        if (!Rv32Csr.exists(address)) {
            return OptionalInt.empty();
        }
        Rv32Csrs registersNow = new Rv32Csrs();
        registersNow.restore(machine);
        return OptionalInt.of(registersNow.read(address));
    }
}
