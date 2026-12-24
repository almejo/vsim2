package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.ProblemSource;
import cl.almejo.vsim.core.value.Value;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The «Núcleo Game Boy (SM83)» while simulating: its pins around a {@link CoreCycle}, one machine cycle per rising edge
 * of {@code CLK}, with at most one access to the bus (spec 2026-12-17-cpu-game-boy §4).
 *
 * <p>After an edge the part puts A, DO, RD, WR (and HALT, IACK) of the cycle that is <em>about to run</em>, one unit
 * later; at the next edge it takes DI, runs that cycle and puts those of the next one. So a VSim RAM on the same clock
 * sees, at the edge, the A, DO and WR of the cycle before.
 *
 * <p>DMA = 1 (the video copies to its OAM and owns the bus) is not an edge event: the core reacts in the very settle
 * it sees it, with delay 0, letting go of A, DO, RD and WR (Z) and announcing again the cycle the next edge runs,
 * now as a cycle without the bus; when DMA drops it takes them back the same way. The video raises DMA after an edge
 * and drives A from then on, so no cycle has two drivers on A. The next edge runs the cycle under the DMA it was
 * announced with. DMA unconnected counts as 0; one that is not a 0 or a 1 counts as 0 and is shown as a problem.
 *
 * <p>RST = 1 at an edge restarts the core. Unconnected RST and IRQ count as 0; one that is not a 0 or a 1 changes
 * nothing (the core goes on, IRQ counts as 0) and is shown as a problem ({@link GameBoyCoreProblem}), as is a CLK
 * driven Z or in conflict (which is never an edge). A read nobody answered (Z), in conflict or undefined stops the core
 * with its problem, unless «Leer FF».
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
    private static final long STATE_BYTES = 400;

    private final CoreCycle cycle;
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    private boolean clockUndefined;
    private boolean resetUndefined;
    private boolean interruptsUndefined;
    private boolean dmaUndefined;
    private final boolean bootsFromZero;
    private VisibleState visibleState;

    GameBoyCoreBehavior(Map<String, Object> parameters) {
        cycle = new CoreCycle(GameBoyCoreTypes.options(parameters));
        bootsFromZero = GameBoyCoreTypes.bootsFromZero(parameters);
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
        if (undefined == dmaUndefined && released == cycle.released()) {
            return;
        }
        dmaUndefined = undefined;
        visibleState = null;
        announce(context, 0, cycle.interrupts());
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
            cycle.reset();
        } else {
            cycle.edge(cycle.wantsData() ? new InputBus(context.input(DATA_IN)) : CoreCycle.NO_DATA);
        }
        visibleState = null;
        announce(context, OUTPUT_DELAY, undefinedInterrupts ? 0 : interrupts);
    }

    @Override
    public Optional<InstructionProgress> instructionProgress() {
        return Optional.of(cycle.instructionProgress());
    }

    private void announce(BehaviorContext context, long delay) {
        announce(context, delay, (int) Math.max(0, bits(context, INTERRUPTS)));
    }

    /** Announces the next cycle and puts its access on the pins. */
    private void announce(BehaviorContext context, long delay, int interrupts) {
        cycle.announce(interrupts, isReleased(context));
        Sm83Access access = cycle.access();
        boolean released = cycle.released();
        boolean write = access.kind() == Sm83Access.Kind.WRITE;
        context.drive(ADDRESS, released ? Value.highImpedance(ADDRESS_WIDTH)
                : Value.of(ADDRESS_WIDTH, access.address()), delay);
        context.drive(DATA_OUT, released ? Value.highImpedance(DATA_WIDTH)
                : Value.of(DATA_WIDTH, write ? access.value() : 0), delay);
        driveStrobes(context, delay);
        context.drive(HALT, Value.of(cycle.waiting()), delay);
        context.drive(ACKNOWLEDGE, Value.of(INTERRUPT_WIDTH, cycle.interruptTaken()), delay);
    }

    /**
     * RD and WR of the access announced: Z while DMA owns the bus (a WE in Z reads as 0, no stray write), 0 for an
     * access served inside (nothing outside may answer or write), and 0 when RST is 1: the core will not run that
     * cycle at the next edge (it restarts), so a memory on the same clock must not see it. RST has to settle before
     * the edge, as a flip-flop's input does.
     */
    private void driveStrobes(BehaviorContext context, long delay) {
        Sm83Access announced = cycle.access();
        boolean outside = bit(context, RESET) != 1 && !announced.inside();
        context.drive(READ, strobe(outside && announced.kind() == Sm83Access.Kind.READ), delay);
        context.drive(WRITE, strobe(outside && announced.kind() == Sm83Access.Kind.WRITE), delay);
    }

    private Value strobe(boolean active) {
        return cycle.released() ? Value.HIGH_IMPEDANCE : Value.of(active);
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

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(CoreCycle.Snapshot cycle, Value previousClock, boolean clockUndefined, boolean resetUndefined,
                 boolean interruptsUndefined, boolean dmaUndefined) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(cycle.save(), edge.previousClock(), clockUndefined, resetUndefined, interruptsUndefined,
                dmaUndefined);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        cycle.restore(state.cycle());
        edge.restorePreviousClock(state.previousClock());
        clockUndefined = state.clockUndefined();
        resetUndefined = state.resetUndefined();
        interruptsUndefined = state.interruptsUndefined();
        dmaUndefined = state.dmaUndefined();
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoyCoreState(cycle.state(), cycle.changed(), cycle.access(), clockUndefined,
                    resetUndefined, interruptsUndefined, cycle.released(), dmaUndefined);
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
        List<GameBoyCoreProblem> problems = cycle.problems(componentId);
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
}
