package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Problem;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.ProblemSource;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The «Núcleo Game Boy (SM83)» while simulating: one machine cycle of {@link Sm83Core} per rising edge of {@code CLK},
 * with at most one access to the bus (spec 2026-12-17-cpu-game-boy §4).
 *
 * <p>The bus is two edges long. After an edge the part puts A, DO, RD, WR (and HALT, IACK) of the cycle that is
 * <em>about to run</em>, one unit later; at the next edge it takes DI, runs that cycle and puts those of the next one.
 * So a VSim RAM on the same clock sees, at the edge, the A, DO and WR of the cycle before. To know a cycle's access
 * before DI is there, the part runs it first on a probe bus that answers 0 and goes back
 * ({@link Sm83Core#restore}): the address of a cycle never depends on the byte it reads, and the interrupts it saw (IRQ
 * at the edge it was announced) are kept for the real run, so both runs are the same cycle. A cycle that reads
 * nothing from the bus does not go back: its probe run is the real one, and the edge only takes it.
 *
 * <p>DMA = 1 (the video copies to its OAM and owns the bus) is not an edge event: the core reacts in the very settle
 * it sees it, with delay 0, letting go of A, DO, RD and WR (Z) and announcing again the cycle the next edge runs,
 * now as a cycle without the bus; when DMA drops it takes them back the same way. The video raises DMA after an edge
 * and drives A from then on, so no cycle has two drivers on A. The next edge runs the cycle under the DMA it was
 * announced with. DMA unconnected counts as 0; one that is not a 0 or a 1 counts as 0 and is shown as a problem.
 *
 * <p>RST = 1 at an edge restarts the core (registers, PC and a problem: all back to the start). Unconnected RST and IRQ
 * count as 0; one that is not a 0 or a 1 changes nothing (the core goes on, IRQ counts as 0) and is shown as a problem
 * ({@link GameBoyCoreProblem}), as is a CLK driven Z or in conflict (which is never an edge). A read nobody answered
 * (Z), in conflict or undefined stops the core with its problem, unless «Leer FF».
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class GameBoyCoreBehavior implements Behavior, ProblemSource {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int DATA_IN = 2;
    static final int INTERRUPTS = 3;
    static final int DMA = 4;
    static final int ADDRESS = 5;
    static final int DATA_OUT = 6;
    static final int READ = 7;
    static final int WRITE = 8;
    static final int HALT = 9;
    static final int ACKNOWLEDGE = 10;
    static final int BOOT = 11;

    /** The outputs move this many units after the edge: a RAM on the same clock still sees the old ones at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    private static final int INTERRUPT_WIDTH = 5;
    private static final int UNDEFINED = -1;
    private static final int UNKNOWN_CHANGES = -1;
    private static final Sm83Bus PROBE_BUS = new ProbeBus();
    private static final long STATE_BYTES = 400;

    private final Sm83Core core;
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    /** The access the part put on the bus after the last edge: the cycle the next edge runs. */
    private Sm83Access announced;
    /** The interrupts that cycle saw (IRQ at the edge it was announced). */
    private int announcedInterrupts;
    /**
     * The state after the last edge: what the part shows and saves. The core itself may be one cycle ahead of it (see
     * {@link #ahead}).
     */
    private Sm83State committed;
    /** The state before the last edge, to work out {@link #changed} when it is drawn; null once that is known. */
    private Sm83State previous;
    /** The registers the last cycle changed, {@link #UNKNOWN_CHANGES} until {@link #changed()} works them out. */
    private int changed;
    /** How many instructions have begun since the start, serving an interrupt counting as one. */
    private long begun;
    /** Whether the last edge began one. */
    private boolean beganAtLastEdge;
    /**
     * Whether the core already ran the announced cycle: one that reads nothing from the bus (a write, an inside access,
     * a cycle without access, a halt) does the same on the probe as at the edge, so the probe's run is kept and the
     * edge only takes it. A read is always run again at the edge, with DI.
     */
    private boolean ahead;
    private boolean clockUndefined;
    private boolean resetUndefined;
    private boolean interruptsUndefined;
    /** Whether the cycle announced is one without the bus (DMA was 1 when it was announced). */
    private boolean announcedReleased;
    private boolean dmaUndefined;
    private final boolean bootsFromZero;
    private VisibleState visibleState;

    GameBoyCoreBehavior(Map<String, Object> parameters) {
        core = new Sm83Core(GameBoyCoreTypes.options(parameters));
        bootsFromZero = GameBoyCoreTypes.bootsFromZero(parameters);
        committed = core.state();
        announced = Sm83Access.none(committed.registers().pc());
    }

    @Override
    public void initialize(BehaviorContext context) {
        edge.start(context.input(CLOCK));
        clockUndefined = isUndefinedClock(context, context.input(CLOCK));
        dmaUndefined = bit(context, DMA) == UNDEFINED;
        context.drive(BOOT, Value.of(bootsFromZero), 0);
        announce(context, 0);
    }

    /** The clean fall of CLK changes nothing: the part acts on the rise, and Z or a conflict is always told. */
    @Override
    public Optional<ClockStep> ignoredStep(int pinIndex) {
        return edge.ignoredStep(pinIndex, CLOCK);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        if (pinIndex == RESET) {
            driveStrobes(context, OUTPUT_DELAY);
        }
        if (pinIndex == DMA) {
            dmaChanged(context);
        }
        if (pinIndex != CLOCK) {
            return;
        }
        Value clock = context.input(CLOCK);
        boolean undefined = isUndefinedClock(context, clock);
        if (undefined != clockUndefined) {
            clockUndefined = undefined;
            visibleState = null;
        }
        if (edge.step(clock)) {
            atEdge(context);
        }
    }

    /** DMA moved: if the bus changed hands, the pins follow in this very settle and the cycle is announced again. */
    private void dmaChanged(BehaviorContext context) {
        boolean undefined = bit(context, DMA) == UNDEFINED;
        boolean released = isReleased(context);
        if (undefined == dmaUndefined && released == announcedReleased) {
            return;
        }
        dmaUndefined = undefined;
        visibleState = null;
        announce(context, 0, announcedInterrupts);
    }

    /** DMA is 1: the bus belongs to the video. Unconnected and undefined count as 0. */
    private static boolean isReleased(BehaviorContext context) {
        return bit(context, DMA) == 1;
    }

    /** CLK is a problem when something drives it and it is neither 0 nor 1; a pin nobody drives is just free. */
    private static boolean isUndefinedClock(BehaviorContext context, Value clock) {
        return !clock.isFullyDefined() && context.isDriven(CLOCK);
    }

    private void atEdge(BehaviorContext context) {
        int reset = bit(context, RESET);
        int interrupts = (int) bits(context, INTERRUPTS);
        boolean undefinedInterrupts = interrupts == UNDEFINED;
        resetUndefined = reset == UNDEFINED;
        interruptsUndefined = undefinedInterrupts;
        if (reset == 1) {
            core.reset();
            changed = 0;
            previous = null;
            beganAtLastEdge = false;
        } else {
            if (!ahead) {
                core.cycle(new InputBus(context.input(DATA_IN)), announcedInterrupts, announcedReleased);
            }
            previous = committed;
            changed = UNKNOWN_CHANGES;
            beganAtLastEdge = beginsAnInstruction(committed);
            if (beganAtLastEdge) {
                begun++;
            }
        }
        ahead = false;
        committed = core.state();
        visibleState = null;
        announce(context, OUTPUT_DELAY, undefinedInterrupts ? 0 : interrupts);
    }

    /**
     * Whether the cycle run from {@code before} is the first of an instruction or of the five that serve an interrupt:
     * not while HALT or STOP wait or a problem stopped it, not in the middle of an instruction.
     */
    private static boolean beginsAnInstruction(Sm83State before) {
        return before.mode() == Sm83State.Mode.RUNNING
                && before.instruction().cycle() >= before.instruction().cycles();
    }

    @Override
    public Optional<InstructionProgress> instructionProgress() {
        return Optional.of(new InstructionProgress(begun, beganAtLastEdge,
                committed.mode() == Sm83State.Mode.STOPPED_BY_PROBLEM));
    }

    private void announce(BehaviorContext context, long delay) {
        announce(context, delay, (int) Math.max(0, bits(context, INTERRUPTS)));
    }

    /**
     * Runs the next cycle on a probe bus to learn what it will do on the bus, goes back when that cycle reads (the edge
     * runs it again with DI), and puts that on the pins.
     * {@code interrupts} is what IRQ shows now: the real run will see the same.
     */
    private void announce(BehaviorContext context, long delay, int interrupts) {
        if (ahead) {
            core.restore(committed);
        }
        boolean released = isReleased(context);
        core.cycle(PROBE_BUS, interrupts, released);
        Sm83Access access = core.lastAccess();
        int taken = core.interruptTaken();
        ahead = access.kind() != Sm83Access.Kind.READ;
        if (!ahead) {
            core.restore(committed);
        }
        announced = access;
        announcedInterrupts = interrupts;
        announcedReleased = released;
        boolean write = access.kind() == Sm83Access.Kind.WRITE;
        boolean waiting = committed.mode() == Sm83State.Mode.HALTED || committed.mode() == Sm83State.Mode.STOPPED;
        context.drive(ADDRESS, released ? Value.highImpedance(ADDRESS_WIDTH)
                : Value.of(ADDRESS_WIDTH, access.address()), delay);
        context.drive(DATA_OUT, released ? Value.highImpedance(DATA_WIDTH)
                : Value.of(DATA_WIDTH, write ? access.value() : 0), delay);
        driveStrobes(context, delay);
        context.drive(HALT, Value.of(waiting), delay);
        context.drive(ACKNOWLEDGE, Value.of(INTERRUPT_WIDTH, taken), delay);
    }

    /**
     * RD and WR of the access announced: Z while DMA owns the bus (a WE in Z reads as 0, no stray write), 0 for an
     * access served inside (nothing outside may answer or write), and 0 when RST is 1: the core will not run that
     * cycle at the next edge (it restarts), so a memory on the same clock must not see it. RST has to settle before
     * the edge, as a flip-flop's input does.
     */
    private void driveStrobes(BehaviorContext context, long delay) {
        boolean outside = bit(context, RESET) != 1 && !announced.inside();
        context.drive(READ, strobe(outside && announced.kind() == Sm83Access.Kind.READ), delay);
        context.drive(WRITE, strobe(outside && announced.kind() == Sm83Access.Kind.WRITE), delay);
    }

    private Value strobe(boolean active) {
        return announcedReleased ? Value.HIGH_IMPEDANCE : Value.of(active);
    }

    /** A 1-bit input as 0 or 1: unconnected counts as 0, anything else that is not a 0 or a 1 is {@link #UNDEFINED}. */
    private static int bit(BehaviorContext context, int pinIndex) {
        return (int) bits(context, pinIndex);
    }

    /** An input pin's number: unconnected counts as 0, a Z, conflict or part-Z value is {@link #UNDEFINED}. */
    private static long bits(BehaviorContext context, int pinIndex) {
        Value value = context.input(pinIndex);
        if (value.isFullyDefined()) {
            return value.bits();
        }
        return value.isFullyHighImpedance() && !context.isDriven(pinIndex) ? 0 : UNDEFINED;
    }

    /** What DI is at the edge, as the core's bus answers it: a byte or one of the negative failures. */
    private static final class InputBus implements Sm83Bus {

        private final Value data;

        InputBus(Value data) {
            this.data = data;
        }

        @Override
        public int read(int address) {
            if (data.isFullyDefined()) {
                return (int) data.bits();
            }
            if (data.conflict()) {
                return CONFLICT;
            }
            return data.isFullyHighImpedance() ? UNANSWERED : Sm83Bus.UNDEFINED;
        }

        @Override
        public void write(int address, int value) {
            // the write is on the pins already: the memory took it at this edge
        }
    }

    /** Answers every read with 0 and drops every write: only the access the core asks for matters. */
    private static final class ProbeBus implements Sm83Bus {

        @Override
        public int read(int address) {
            return 0;
        }

        @Override
        public void write(int address, int value) {
            // nothing to do: the core remembers its last access
        }
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(Sm83State core, Value previousClock, Sm83Access announced, int announcedInterrupts, int changed,
                 boolean clockUndefined, boolean resetUndefined, boolean interruptsUndefined,
                 boolean announcedReleased, boolean dmaUndefined, long begun, boolean beganAtLastEdge)
            implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(committed, edge.previousClock(), announced, announcedInterrupts, changed(),
                clockUndefined, resetUndefined, interruptsUndefined, announcedReleased, dmaUndefined, begun,
                beganAtLastEdge);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        core.restore(state.core());
        committed = state.core();
        previous = null;
        ahead = false;
        edge.restorePreviousClock(state.previousClock());
        announced = state.announced();
        announcedInterrupts = state.announcedInterrupts();
        changed = state.changed();
        clockUndefined = state.clockUndefined();
        resetUndefined = state.resetUndefined();
        interruptsUndefined = state.interruptsUndefined();
        announcedReleased = state.announcedReleased();
        dmaUndefined = state.dmaUndefined();
        begun = state.begun();
        beganAtLastEdge = state.beganAtLastEdge();
        visibleState = null;
    }

    /** The registers the last cycle changed, worked out the first time they are asked for. */
    private int changed() {
        if (changed == UNKNOWN_CHANGES) {
            changed = GameBoyCoreState.changedBetween(previous, committed);
            previous = null;
        }
        return changed;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoyCoreState(committed, changed(), announced, clockUndefined,
                    resetUndefined, interruptsUndefined, announcedReleased, dmaUndefined);
            visibleState = shown;
        }
        return shown;
    }

    /**
     * What is wrong with this part now, for the Problemas list: why the core stopped, then the inputs it read as
     * something else than a 0 or a 1. {@code componentId} is the part's id in the flat circuit.
     */
    @Override
    public List<GameBoyCoreProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoyCoreProblem> problems = new ArrayList<>();
        Sm83Problem stopped = committed.problem();
        if (stopped != null) {
            problems.add(GameBoyCoreProblem.of(componentId, causeOf(stopped.kind()), stopped.address()));
        }
        if (committed.busDuringDmaAddress() != Sm83State.NO_ADDRESS) {
            problems.add(GameBoyCoreProblem.of(componentId, GameBoyCoreProblem.Cause.BUS_DURING_DMA_LOST,
                    committed.busDuringDmaAddress()));
        }
        if (clockUndefined) {
            problems.add(GameBoyCoreProblem.ofInput(componentId, GameBoyCoreProblem.Cause.UNDEFINED_CLOCK));
        }
        if (resetUndefined) {
            problems.add(GameBoyCoreProblem.ofInput(componentId, GameBoyCoreProblem.Cause.UNDEFINED_RESET));
        }
        if (interruptsUndefined) {
            problems.add(GameBoyCoreProblem.ofInput(componentId, GameBoyCoreProblem.Cause.UNDEFINED_INTERRUPTS));
        }
        if (dmaUndefined) {
            problems.add(GameBoyCoreProblem.ofInput(componentId, GameBoyCoreProblem.Cause.UNDEFINED_DMA));
        }
        return problems;
    }

    private static GameBoyCoreProblem.Cause causeOf(Sm83Problem.Kind kind) {
        return switch (kind) {
            case ILLEGAL_OPCODE -> GameBoyCoreProblem.Cause.ILLEGAL_OPCODE;
            case UNANSWERED_READ -> GameBoyCoreProblem.Cause.UNANSWERED_READ;
            case CONFLICT_READ -> GameBoyCoreProblem.Cause.CONFLICT_READ;
            case UNDEFINED_READ -> GameBoyCoreProblem.Cause.UNDEFINED_READ;
            case BUS_DURING_DMA -> GameBoyCoreProblem.Cause.BUS_DURING_DMA;
        };
    }
}
