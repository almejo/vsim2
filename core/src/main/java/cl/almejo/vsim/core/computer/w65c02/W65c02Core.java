package cl.almejo.vsim.core.computer.w65c02;

import java.util.Objects;
import java.util.Optional;

/**
 * The W65C02S, one cycle of {@code PHI2} per {@link #cycle}, always with exactly one access to the bus: the part calls
 * it at each falling edge of its clock. The address of a cycle never depends on the byte it reads, so the part can
 * learn the next cycle's access with a run on a bus that answers anything and go back ({@link #restore}).
 *
 * <p>A new core is about to do the seven cycles of the reset. The reserved opcodes do nothing, as in the chip, and
 * leave their address in {@link W65c02State#reservedAddress()}.
 *
 * <p>Known limits: when a branch is taken, or two interrupts come one cycle apart, the real chip may look at the
 * interrupts a cycle earlier or later than here; the datasheet does not say.
 *
 * <p>Not thread-safe: the simulation thread owns it.
 */
public final class W65c02Core {

    private final W65c02Machine machine = new W65c02Machine();

    public W65c02Core() {
        reset();
    }

    /** One cycle on {@code bus}, with the control pins as {@code inputs} at its end. */
    public void cycle(W65c02Bus bus, W65c02Inputs inputs) {
        Objects.requireNonNull(bus, "bus");
        Objects.requireNonNull(inputs, "inputs");
        if (inputs.reset()) {
            reset();
            return;
        }
        if (inputs.hold()) {
            latch(inputs);
            return;
        }
        machine.beginCycle(bus);
        try {
            switch (machine.mode) {
                case RUNNING -> run();
                case WAITING, STOPPED -> machine.idle();
                case STOPPED_BY_PROBLEM -> machine.readUnused(machine.lastAccess.address());
            }
        } catch (W65c02Machine.ReadFailed stopped) {
            // Not lost: the read put its problem in the state and stopped the processor; the cycle ends here.
            assert machine.problem.isPresent() : stopped;
        }
        look(inputs);
    }

    /** What RESB = 0 does: the next cycle is the first of the reset. A, X, Y and most flags stay, as in the chip. */
    public void reset() {
        machine.mode = W65c02State.Mode.RUNNING;
        machine.problem = Optional.empty();
        machine.reservedAddress = W65c02State.NO_ADDRESS;
        machine.interrupts = W65c02State.Interrupts.NONE;
        machine.beginSequence(W65c02State.Kind.RESET);
        machine.pending = W65c02Program.RESET;
        machine.cycles = machine.pending.size();
    }

    /** SOB fell: V becomes 1. */
    public void setOverflow() {
        machine.setFlag(W65c02Flags.OVERFLOW, true);
    }

    /** An immutable copy of the whole state, to show it or to {@link #restore} it later. */
    public W65c02State state() {
        return machine.state();
    }

    /** Back to {@code state}, even one taken in the middle of an instruction: the next cycle goes on from there. */
    public void restore(W65c02State state) {
        machine.restore(Objects.requireNonNull(state, "state"));
    }

    /** The bus access of the last cycle. */
    public W65c02Access lastAccess() {
        return machine.lastAccess;
    }

    private void run() {
        if (machine.pending.isEmpty()) {
            begin();
        } else {
            step();
        }
        dropStepsNotDue();
    }

    private void step() {
        W65c02Step step = machine.pending.getFirst();
        machine.pending = machine.pending.subList(1, machine.pending.size());
        machine.cycle++;
        step.run(machine);
    }

    /** The first cycle of an instruction, or of the interrupt that takes its place. */
    private void begin() {
        if (!machine.interrupts.seenBefore()) {
            fetch();
            return;
        }
        boolean nonMaskable = machine.interrupts.nonMaskablePending();
        machine.beginSequence(nonMaskable ? W65c02State.Kind.NON_MASKABLE_INTERRUPT : W65c02State.Kind.INTERRUPT);
        machine.interrupts = W65c02State.Interrupts.NONE;
        machine.cycle = 1;
        machine.signal = W65c02Access.Signal.OPCODE_FETCH;
        machine.idle();
        machine.pending = W65c02Program.INTERRUPT;
    }

    private void fetch() {
        machine.beginSequence(W65c02State.Kind.INSTRUCTION);
        machine.cycle = 1;
        machine.cycles = 1;
        machine.signal = W65c02Access.Signal.OPCODE_FETCH;
        machine.code = machine.readImmediate();
        W65c02Opcode opcode = machine.opcode();
        machine.taken = W65c02Flow.isTaken(machine, opcode);
        machine.pending = W65c02Program.of(machine.code);
        if (opcode.isReserved() && machine.reservedAddress == W65c02State.NO_ADDRESS) {
            machine.reservedAddress = machine.sequenceAddress;
        }
    }

    /**
     * Drops the steps at the front whose condition does not hold (when a step comes to the front its condition is
     * already decided) and counts the cycles, as far as they are known.
     */
    private void dropStepsNotDue() {
        while (!machine.pending.isEmpty() && !machine.pending.getFirst().isDue(machine)) {
            machine.pending = machine.pending.subList(1, machine.pending.size());
        }
        int due = 0;
        for (W65c02Step step : machine.pending) {
            due += step.isDue(machine) ? 1 : 0;
        }
        machine.cycles = machine.cycle + due;
    }

    /** Looks at the interrupts at the end of a cycle, and wakes the processor after WAI. */
    private void look(W65c02Inputs inputs) {
        latch(inputs);
        boolean nonMaskable = machine.interrupts.nonMaskablePending();
        boolean served = nonMaskable || inputs.interrupt() && !machine.flag(W65c02Flags.INTERRUPTS_DISABLED);
        // After a vector the first instruction there always runs: what was seen before I became 1 does not count.
        boolean seenBefore = machine.interrupts.seenLastCycle()
                && machine.lastAccess.signal() != W65c02Access.Signal.VECTOR_PULL;
        machine.interrupts = new W65c02State.Interrupts(nonMaskable, served, seenBefore);
        if (machine.mode == W65c02State.Mode.WAITING && (nonMaskable || inputs.interrupt())) {
            machine.mode = W65c02State.Mode.RUNNING;
            machine.interrupts = new W65c02State.Interrupts(nonMaskable, served, served);
        }
    }

    private void latch(W65c02Inputs inputs) {
        if (inputs.nonMaskableInterrupt()) {
            machine.interrupts = new W65c02State.Interrupts(true, machine.interrupts.seenLastCycle(),
                    machine.interrupts.seenBefore());
        }
    }
}
