package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.computer.w65c02.W65c02Access;
import cl.almejo.vsim.core.computer.w65c02.W65c02Bus;
import cl.almejo.vsim.core.computer.w65c02.W65c02Core;
import cl.almejo.vsim.core.computer.w65c02.W65c02Inputs;
import cl.almejo.vsim.core.computer.w65c02.W65c02Problem;
import cl.almejo.vsim.core.computer.w65c02.W65c02State;
import cl.almejo.vsim.core.simulation.Cpu6502Problem;
import cl.almejo.vsim.core.simulation.ProblemSource;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The «CPU 6502 (W65C02S)» while simulating: a cycle of {@link W65c02Core} per cycle of {@code PHI2}, which ends when
 * {@code PHI2} falls, as in the chip.
 *
 * <p>At the fall the part takes D, RDY and the interrupts, does the cycle and, one unit later, puts A, RWB, SYNC, VPB
 * and MLB of the next one. In a write it drives D only while PHI2 is 1 and lets go one unit after the fall: a VSim RAM
 * that writes on the falling edge takes the byte, and one with a single D has the low half of PHI2 to let go of the
 * bus, so there are never two drivers. To know the next cycle's access before its byte is there, the part runs it on a
 * bus that answers 0 and goes back: the address of a cycle never depends on the byte it reads.
 *
 * <p>RDY = 0 at the fall: the same cycle again. RESB = 0 at the fall: in reset, until the first fall with it at 1. BE =
 * 0 lets go of A, D and RWB at once, without waiting for PHI2. NMIB is seen whenever it falls; SOB when it is 0 at a
 * rise of PHI2 and was 1 at the one before. What is wrong with the inputs is {@link Cpu6502Inputs}'s.
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class Cpu6502Behavior implements Behavior, ProblemSource {

    /** The outputs move this many units after the edge of PHI2: a RAM on the same clock still sees the old ones. */
    static final long OUTPUT_DELAY = 1;
    private static final long STATE_BYTES = 600;
    private static final Value ADDRESS_RELEASED = Value.highImpedance(Cpu6502Pinout.ADDRESS_WIDTH);
    private static final Value DATA_RELEASED = Value.highImpedance(Cpu6502Pinout.DATA_WIDTH);
    private static final W65c02Bus PROBE_BUS = new ProbeBus();

    private final boolean allPins;
    private final W65c02Core core = new W65c02Core();
    private final ClockEdgeDetector fall = ClockEdgeDetector.forEdge(StandardParameters.FALLING);
    private final ClockEdgeDetector rise = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    private Cpu6502Inputs inputs = Cpu6502Inputs.NONE;
    /** The state after the last cycle, where the core always is between two events, and the one before it. */
    private W65c02State committed = core.state();
    private W65c02State previous = committed;
    /** The access the pins show now: the cycle the next fall of PHI2 ends. */
    private W65c02Access announced = core.lastAccess();
    private boolean nonMaskableSeen;
    /** SOB as it was at the last rise of PHI2. */
    private boolean overflowWasLow;
    private LastCycle last = LastCycle.NONE;
    private VisibleState visibleState;

    Cpu6502Behavior(boolean allPins) {
        this.allPins = allPins;
    }

    @Override
    public void initialize(BehaviorContext context) {
        Value clock = context.input(Cpu6502Pinout.CLOCK);
        fall.start(clock);
        rise.start(clock);
        inputs = Cpu6502Inputs.read(context, allPins);
        overflowWasLow = inputs.isLow(Cpu6502Pinout.SET_OVERFLOW);
        announce();
        drive(context, 0);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        if (pinIndex == Cpu6502Pinout.DATA) {
            return;
        }
        Cpu6502Inputs before = inputs;
        inputs = Cpu6502Inputs.read(context, allPins);
        if (!inputs.equals(before)) {
            visibleState = null;
        }
        nonMaskableSeen |= inputs.fell(Cpu6502Pinout.NON_MASKABLE_INTERRUPT, before);
        if (inputs.isLow(Cpu6502Pinout.BUS_ENABLE) != before.isLow(Cpu6502Pinout.BUS_ENABLE)) {
            driveBus(context, 0);
            // and again in place of what an edge of PHI2 at this same instant left on its way
            driveBus(context, OUTPUT_DELAY);
        }
        if (pinIndex == Cpu6502Pinout.CLOCK) {
            clockChanged(context, context.input(Cpu6502Pinout.CLOCK));
        }
    }

    private void clockChanged(BehaviorContext context, Value clock) {
        if (rise.step(clock)) {
            atRise(context);
        }
        if (fall.step(clock)) {
            atFall(context);
        }
    }

    /** The second half of the cycle: SOB is looked at and a write puts its byte on D. */
    private void atRise(BehaviorContext context) {
        boolean overflowLow = inputs.isLow(Cpu6502Pinout.SET_OVERFLOW);
        if (overflowLow && !overflowWasLow) {
            core.setOverflow();
            committed = core.state();
            visibleState = null;
            announce();
        }
        overflowWasLow = overflowLow;
        driveBus(context, OUTPUT_DELAY);
    }

    /** The end of the cycle: the core does it with what D holds now, and the pins go on to the next one. */
    private void atFall(BehaviorContext context) {
        boolean reset = inputs.isLow(Cpu6502Pinout.RESET);
        boolean held = !reset && inputs.isLow(Cpu6502Pinout.READY);
        boolean begins = !reset && !held && committed.mode() == W65c02State.Mode.RUNNING
                && committed.isBetweenInstructions();
        last = new LastCycle(held, inputs.isLow(Cpu6502Pinout.BUS_ENABLE), begins, last.begun() + (begins ? 1 : 0));
        core.cycle(new DataBus(context.input(Cpu6502Pinout.DATA)),
                new W65c02Inputs(reset, held, inputs.isLow(Cpu6502Pinout.INTERRUPT), nonMaskableSeen));
        nonMaskableSeen = false;
        previous = reset ? core.state() : committed;
        committed = core.state();
        visibleState = null;
        announce();
        drive(context, OUTPUT_DELAY);
    }

    /** Runs the next cycle on a bus that answers 0 to learn its access, and goes back. */
    private void announce() {
        core.cycle(PROBE_BUS, W65c02Inputs.NONE);
        announced = core.lastAccess();
        core.restore(committed);
    }

    private void drive(BehaviorContext context, long delay) {
        driveBus(context, delay);
        W65c02Access.Signal signal = announced.signal();
        context.drive(Cpu6502Pinout.SYNC, Value.of(signal == W65c02Access.Signal.OPCODE_FETCH), delay);
        if (allPins) {
            context.drive(Cpu6502Pinout.VECTOR_PULL, Value.of(signal != W65c02Access.Signal.VECTOR_PULL), delay);
            context.drive(Cpu6502Pinout.MEMORY_LOCK, Value.of(signal != W65c02Access.Signal.MEMORY_LOCK), delay);
        }
    }

    /** A, RWB and D: the three BE lets go of; D only in a write and while PHI2 is 1. */
    private void driveBus(BehaviorContext context, long delay) {
        boolean enabled = !inputs.isLow(Cpu6502Pinout.BUS_ENABLE);
        boolean write = announced.kind() == W65c02Access.Kind.WRITE;
        boolean secondHalf = context.input(Cpu6502Pinout.CLOCK).equals(Value.ONE);
        context.drive(Cpu6502Pinout.ADDRESS, enabled ? Value.of(Cpu6502Pinout.ADDRESS_WIDTH, announced.address())
                : ADDRESS_RELEASED, delay);
        context.drive(Cpu6502Pinout.READ_WRITE, enabled ? Value.of(!write) : Value.HIGH_IMPEDANCE, delay);
        context.drive(Cpu6502Pinout.DATA, enabled && write && secondHalf
                ? Value.of(Cpu6502Pinout.DATA_WIDTH, announced.value()) : DATA_RELEASED, delay);
    }

    @Override
    public Optional<InstructionProgress> instructionProgress() {
        boolean stopped = committed.mode() == W65c02State.Mode.STOPPED_BY_PROBLEM;
        return Optional.of(new InstructionProgress(last.begun(), last.begins(), stopped));
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new Cpu6502State(committed, Cpu6502State.changedBetween(previous, committed), announced,
                    last.held(), last.offBus(), inputs.isLow(Cpu6502Pinout.BUS_ENABLE), inputs.undefinedNames());
            visibleState = shown;
        }
        return shown;
    }

    /** Why the CPU stopped, the first reserved opcode it ran since the reset, and what is wrong with its inputs. */
    @Override
    public List<Cpu6502Problem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<Cpu6502Problem> problems = new ArrayList<>();
        committed.problem().ifPresent(problem -> problems.add(Cpu6502Problem.at(componentId, causeOf(problem.kind()),
                problem.address())));
        if (committed.reservedAddress() != W65c02State.NO_ADDRESS) {
            problems.add(Cpu6502Problem.at(componentId, Cpu6502Problem.Cause.RESERVED_OPCODE,
                    committed.reservedAddress()));
        }
        problems.addAll(inputs.problems(componentId));
        return problems;
    }

    private static Cpu6502Problem.Cause causeOf(W65c02Problem.Kind kind) {
        return switch (kind) {
            case UNANSWERED_READ -> Cpu6502Problem.Cause.UNANSWERED_READ;
            case CONFLICT_READ -> Cpu6502Problem.Cause.CONFLICT_READ;
            case UNDEFINED_READ -> Cpu6502Problem.Cause.UNDEFINED_READ;
        };
    }

    /**
     * How the last cycle went: whether RDY {@code held} it back, whether it was {@code offBus} (BE at 0 when it ended),
     * whether an instruction {@code begins} in it, and how many have {@code begun} so far.
     */
    private record LastCycle(boolean held, boolean offBus, boolean begins, long begun) {

        private static final LastCycle NONE = new LastCycle(false, false, false, 0);
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    private record State(W65c02State committed, W65c02State previous, W65c02Access announced, Cpu6502Inputs inputs,
                         Value clock, boolean nonMaskableSeen, boolean overflowWasLow,
                         LastCycle last) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(committed, previous, announced, inputs, fall.previousClock(), nonMaskableSeen,
                overflowWasLow, last);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        core.restore(state.committed());
        committed = state.committed();
        previous = state.previous();
        announced = state.announced();
        inputs = state.inputs();
        fall.restorePreviousClock(state.clock());
        rise.restorePreviousClock(state.clock());
        nonMaskableSeen = state.nonMaskableSeen();
        overflowWasLow = state.overflowWasLow();
        last = state.last();
        visibleState = null;
    }

    /** What D holds at the fall of PHI2, as the core's bus answers it. */
    private record DataBus(Value data) implements W65c02Bus {

        @Override
        public int read(int address) {
            if (data.isFullyDefined()) {
                return (int) data.bits();
            }
            if (data.conflict()) {
                return CONFLICT;
            }
            return data.isFullyHighImpedance() ? UNANSWERED : UNDEFINED;
        }

        @Override
        public void write(int address, int value) {
            // the byte is on D already: the memory takes it at this edge
        }
    }

    /** Answers every read with 0 and drops every write: only the access the core asks for matters. */
    private static final class ProbeBus implements W65c02Bus {

        @Override
        public int read(int address) {
            return 0;
        }

        @Override
        public void write(int address, int value) {
            // nothing to do: the core remembers its last access
        }
    }
}
