package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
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
 * IRQ is followed the same way, but only as it moves with an edge's outputs ({@link #interruptsChanged}).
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
    private static final int PIN_COUNT = 12;

    /** The outputs move this many units after the edge: a RAM on the same clock still sees the old ones at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    private static final int INTERRUPT_WIDTH = 5;
    private static final int UNDEFINED = -1;
    private static final long STATE_BYTES = 700;

    private final Sm83Options options;
    private final CoreCycle cycle;
    private final EdgeOutputs outputs = new EdgeOutputs(PIN_COUNT);
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    private boolean clockUndefined;
    private boolean resetUndefined;
    private boolean interruptsUndefined;
    private boolean dmaUndefined;
    private final boolean bootsFromZero;
    /** The part goes on from the one it replaces ({@link #adoptStateFrom}): it does not start again. */
    private boolean adopted;
    private VisibleState visibleState;

    GameBoyCoreBehavior(Map<String, Object> parameters) {
        options = GameBoyCoreTypes.options(parameters);
        cycle = new CoreCycle(options);
        bootsFromZero = GameBoyCoreTypes.bootsFromZero(parameters);
    }

    @Override
    public void initialize(BehaviorContext context) {
        outputs.drive(context, BOOT, Value.of(bootsFromZero), 0);
        if (adopted) {
            adopted = false;
            // the same cycle as before, with the interrupts it was announced with
            announce(context, outputs.putBackAtTheEdge(context) ? OUTPUT_DELAY : 0, cycle.interrupts());
            return;
        }
        edge.start(context.input(CLOCK));
        clockUndefined = isUndefinedClock(context, context.input(CLOCK));
        dmaUndefined = bit(context, DMA) == UNDEFINED;
        announce(context, 0);
    }

    /**
     * «Mostrar registros» changes the part's size and nothing of what it does: the core goes on where it was. With
     * another «Arranque», «Lectura sin respuesta» or «RAM alta interna» it is another core, and starts again.
     */
    @Override
    public void adoptStateFrom(Behavior previous) {
        if (previous instanceof GameBoyCoreBehavior core && core.options.equals(options)) {
            restoreState(core.saveState());
            adopted = true;
        }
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
        if (pinIndex == INTERRUPTS) {
            interruptsChanged(context);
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

    /**
     * IRQ moved. When it does with the outputs of an edge, what that edge did to it (a write to IF) has to count
     * before the instruction that follows, so the cycle the next edge runs is announced again in this very settle. At
     * any other moment it waits for the next edge: a circuit of its own that clears the request with IACK does not take
     * back the interrupt that IACK says is being served.
     *
     * <p>So the Sistema has to be joined to IRQ directly: with a gate between them the change comes later than the
     * outputs of the edge, and an interrupt asked for by writing IF is served one instruction late.
     */
    private void interruptsChanged(BehaviorContext context) {
        int interrupts = requested(context);
        if (outputs.sinceEdge(context) == OUTPUT_DELAY && interrupts != cycle.interrupts()) {
            visibleState = null;
            announce(context, 0, interrupts);
        }
    }

    /** The interrupts IRQ asks for: none when it is not all 0s and 1s. */
    private static int requested(BehaviorContext context) {
        return (int) Math.max(0, bits(context, INTERRUPTS));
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
        outputs.beginEdge(context);
        int reset = bit(context, RESET);
        resetUndefined = reset == UNDEFINED;
        interruptsUndefined = bits(context, INTERRUPTS) == UNDEFINED;
        if (reset == 1) {
            cycle.reset();
        } else {
            cycle.edge(cycle.wantsData() ? new InputBus(context.input(DATA_IN)) : CoreCycle.NO_DATA);
        }
        visibleState = null;
        announce(context, OUTPUT_DELAY);
    }

    @Override
    public Optional<InstructionProgress> instructionProgress() {
        return Optional.of(cycle.instructionProgress());
    }

    private void announce(BehaviorContext context, long delay) {
        announce(context, delay, requested(context));
    }

    /** Announces the next cycle and puts its access on the pins. */
    private void announce(BehaviorContext context, long delay, int interrupts) {
        cycle.announce(interrupts, isReleased(context));
        Sm83Access access = cycle.access();
        boolean released = cycle.released();
        boolean write = access.kind() == Sm83Access.Kind.WRITE;
        outputs.drive(context, ADDRESS, released ? Value.highImpedance(ADDRESS_WIDTH)
                : Value.of(ADDRESS_WIDTH, access.address()), delay);
        outputs.drive(context, DATA_OUT, released ? Value.highImpedance(DATA_WIDTH)
                : Value.of(DATA_WIDTH, write ? access.value() : 0), delay);
        driveStrobes(context, delay);
        outputs.drive(context, HALT, Value.of(cycle.waiting()), delay);
        outputs.drive(context, ACKNOWLEDGE, Value.of(INTERRUPT_WIDTH, cycle.interruptTaken()), delay);
    }

    /**
     * RD and WR of the access announced ({@link CoreCycle#reads}): Z while DMA owns the bus (a WE in Z reads as 0, no
     * stray write).
     */
    private void driveStrobes(BehaviorContext context, long delay) {
        boolean resetting = bit(context, RESET) == 1;
        outputs.drive(context, READ, strobe(cycle.reads(resetting)), delay);
        outputs.drive(context, WRITE, strobe(cycle.writes(resetting)), delay);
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
            return GameBoyBusPins.answerOn(data);
        }

        @Override
        public void write(int address, int value) {
            // the write is on the pins already: the memory took it at this edge
        }
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(CoreCycle.Snapshot cycle, Value previousClock, boolean clockUndefined, boolean resetUndefined,
                 boolean interruptsUndefined, boolean dmaUndefined, EdgeOutputs.Snapshot outputs)
            implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(cycle.save(), edge.previousClock(), clockUndefined, resetUndefined, interruptsUndefined,
                dmaUndefined, outputs.save());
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
        outputs.restore(state.outputs());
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
