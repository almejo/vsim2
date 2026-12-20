package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState.Register;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83Problem;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The «Núcleo Game Boy (SM83)» while simulating: one machine cycle of {@link Sm83Core} per rising edge of {@code CLK},
 * with at most one access to the bus (spec 2026-12-17-cpu-game-boy §4).
 *
 * <p>The bus is two edges long. After an edge the part puts A, DO, RD, WR (and HALT, IACK) of the cycle that is
 * <em>about to run</em>, one unit later; at the next edge it takes DI, runs that cycle and puts those of the next one.
 * So a VSim RAM on the same clock sees, at the edge, the A, DO and WR of the cycle before. To know a cycle's access
 * before DI is there, the part runs it first on a probe bus that answers 0 and goes back
 * ({@link Sm83Core#restore}): the address of a cycle never depends on the byte it reads, and the interrupts it saw (IRQ
 * at the edge it was announced) are kept for the real run, so both runs are the same cycle.
 *
 * <p>RST = 1 at an edge restarts the core (registers, PC and a problem: all back to the start). Unconnected RST and IRQ
 * count as 0; one that is not a 0 or a 1 changes nothing (the core goes on, IRQ counts as 0) and is shown as a problem
 * ({@link GameBoyCoreProblem}), as is a CLK driven Z or in conflict (which is never an edge). A read nobody answered
 * (Z), in conflict or undefined stops the core with its problem, unless «Leer FF».
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class GameBoyCoreBehavior implements Behavior {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int DATA_IN = 2;
    static final int INTERRUPTS = 3;
    static final int ADDRESS = 4;
    static final int DATA_OUT = 5;
    static final int READ = 6;
    static final int WRITE = 7;
    static final int HALT = 8;
    static final int ACKNOWLEDGE = 9;

    /** The outputs move this many units after the edge: a RAM on the same clock still sees the old ones at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    private static final int INTERRUPT_WIDTH = 5;
    private static final int UNDEFINED = -1;
    private static final long STATE_BYTES = 400;

    private final Sm83Core core;
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    /** The access the part put on the bus after the last edge: the cycle the next edge runs. */
    private Sm83Access announced;
    /** The interrupts that cycle saw (IRQ at the edge it was announced). */
    private int announcedInterrupts;
    private int changed;
    private boolean clockUndefined;
    private boolean resetUndefined;
    private boolean interruptsUndefined;
    private VisibleState visibleState;

    GameBoyCoreBehavior(Map<String, Object> parameters) {
        core = new Sm83Core(GameBoyCoreTypes.options(parameters));
        announced = Sm83Access.none(core.state().pc());
    }

    @Override
    public void initialize(BehaviorContext context) {
        edge.start(context.input(CLOCK));
        clockUndefined = isUndefinedClock(context, context.input(CLOCK));
        announce(context, 0);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        if (pinIndex == RESET) {
            driveStrobes(context, OUTPUT_DELAY);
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
        } else {
            Sm83State before = core.state();
            core.cycle(new InputBus(context.input(DATA_IN)), announcedInterrupts);
            changed = changedRegisters(before, core.state());
        }
        visibleState = null;
        announce(context, OUTPUT_DELAY, undefinedInterrupts ? 0 : interrupts);
    }

    private void announce(BehaviorContext context, long delay) {
        announce(context, delay, (int) Math.max(0, bits(context, INTERRUPTS)));
    }

    /**
     * Runs the next cycle on a probe bus to learn what it will do on the bus, goes back, and puts that on the pins.
     * {@code interrupts} is what IRQ shows now: the real run will see the same.
     */
    private void announce(BehaviorContext context, long delay, int interrupts) {
        Sm83State committed = core.state();
        core.cycle(new ProbeBus(), interrupts);
        Sm83Access access = core.lastAccess();
        int taken = core.interruptTaken();
        core.restore(committed);
        announced = access;
        announcedInterrupts = interrupts;
        boolean write = access.kind() == Sm83Access.Kind.WRITE;
        boolean waiting = committed.mode() == Sm83State.Mode.HALTED || committed.mode() == Sm83State.Mode.STOPPED;
        context.drive(ADDRESS, Value.of(ADDRESS_WIDTH, access.address()), delay);
        context.drive(DATA_OUT, Value.of(DATA_WIDTH, write ? access.value() : 0), delay);
        driveStrobes(context, delay);
        context.drive(HALT, Value.of(waiting), delay);
        context.drive(ACKNOWLEDGE, Value.of(INTERRUPT_WIDTH, taken), delay);
    }

    /**
     * RD and WR of the access announced, unless RST is 1: the core will not run that cycle at the next edge (it
     * restarts), so a memory on the same clock must not see it. RST has to settle before the edge, as a flip-flop's
     * input does.
     */
    private void driveStrobes(BehaviorContext context, long delay) {
        boolean resetting = bit(context, RESET) == 1;
        context.drive(READ, Value.of(!resetting && announced.kind() == Sm83Access.Kind.READ), delay);
        context.drive(WRITE, Value.of(!resetting && announced.kind() == Sm83Access.Kind.WRITE), delay);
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

    private static int changedRegisters(Sm83State before, Sm83State after) {
        int mask = 0;
        mask |= bitIf(Register.A, before.a() != after.a());
        mask |= bitIf(Register.F, before.f() != after.f());
        mask |= bitIf(Register.B, before.b() != after.b());
        mask |= bitIf(Register.C, before.c() != after.c());
        mask |= bitIf(Register.D, before.d() != after.d());
        mask |= bitIf(Register.E, before.e() != after.e());
        mask |= bitIf(Register.H, before.h() != after.h());
        mask |= bitIf(Register.L, before.l() != after.l());
        mask |= bitIf(Register.PC, before.pc() != after.pc());
        mask |= bitIf(Register.SP, before.sp() != after.sp());
        int flagsChanged = before.f() ^ after.f();
        mask |= bitIf(Register.FLAG_Z, (flagsChanged & 0x80) != 0);
        mask |= bitIf(Register.FLAG_N, (flagsChanged & 0x40) != 0);
        mask |= bitIf(Register.FLAG_H, (flagsChanged & 0x20) != 0);
        mask |= bitIf(Register.FLAG_C, (flagsChanged & 0x10) != 0);
        return mask;
    }

    private static int bitIf(Register register, boolean changed) {
        return changed ? 1 << register.ordinal() : 0;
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
                 boolean clockUndefined, boolean resetUndefined, boolean interruptsUndefined)
            implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(core.state(), edge.previousClock(), announced, announcedInterrupts, changed,
                clockUndefined, resetUndefined, interruptsUndefined);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        core.restore(state.core());
        edge.restorePreviousClock(state.previousClock());
        announced = state.announced();
        announcedInterrupts = state.announcedInterrupts();
        changed = state.changed();
        clockUndefined = state.clockUndefined();
        resetUndefined = state.resetUndefined();
        interruptsUndefined = state.interruptsUndefined();
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoyCoreState(core.state(), changed, announced, clockUndefined,
                    resetUndefined, interruptsUndefined);
            visibleState = shown;
        }
        return shown;
    }

    /**
     * What is wrong with this part now, for the Problemas list: why the core stopped, then the inputs it read as
     * something else than a 0 or a 1. {@code componentId} is the part's id in the flat circuit.
     */
    public List<GameBoyCoreProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoyCoreProblem> problems = new ArrayList<>();
        Sm83Problem stopped = core.state().problem();
        if (stopped != null) {
            problems.add(GameBoyCoreProblem.of(componentId, causeOf(stopped.kind()), stopped.address()));
        }
        if (clockUndefined) {
            problems.add(GameBoyCoreProblem.of(componentId, GameBoyCoreProblem.Cause.UNDEFINED_CLOCK,
                    GameBoyCoreProblem.NO_ADDRESS));
        }
        if (resetUndefined) {
            problems.add(GameBoyCoreProblem.of(componentId, GameBoyCoreProblem.Cause.UNDEFINED_RESET,
                    GameBoyCoreProblem.NO_ADDRESS));
        }
        if (interruptsUndefined) {
            problems.add(GameBoyCoreProblem.of(componentId, GameBoyCoreProblem.Cause.UNDEFINED_INTERRUPTS,
                    GameBoyCoreProblem.NO_ADDRESS));
        }
        return problems;
    }

    private static GameBoyCoreProblem.Cause causeOf(Sm83Problem.Kind kind) {
        return switch (kind) {
            case ILLEGAL_OPCODE -> GameBoyCoreProblem.Cause.ILLEGAL_OPCODE;
            case UNANSWERED_READ -> GameBoyCoreProblem.Cause.UNANSWERED_READ;
            case CONFLICT_READ -> GameBoyCoreProblem.Cause.CONFLICT_READ;
            case UNDEFINED_READ -> GameBoyCoreProblem.Cause.UNDEFINED_READ;
        };
    }
}
