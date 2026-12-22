package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem.Cycle;
import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The «Sistema Game Boy» while simulating: one machine cycle of {@link GameBoySystem} per rising edge of {@code CLK},
 * on the bus the core drives (same timing as the core and the memories: after an edge the master puts A, DO, RD and
 * WR; the part answers DI during the cycle; at the next edge it takes DO and runs that cycle).
 *
 * <p>DI is combinational: the register at A while RD = 1, Z otherwise and off the part's addresses; it follows A, RD
 * and the gamepad's bus at once, and after an edge one unit later, so that the core still reads the old one at the
 * edge. IRQ (the five flags), DIV (the divider's bit 4) and BIOS change one unit after the edge as well. A write is
 * taken at the rising edge with WR = 1 and the address on A. A request on INT (a rising bit, however short) is kept
 * for the next edge, which sets its flag; a level that stays up asks once.
 *
 * <p>RST = 1 at an edge restarts the part with BIOS = BOOT at that edge (BOOT unconnected counts as 0; before the
 * first edge the part follows BOOT too, so a circuit with no reset starts right). Unconnected inputs count as 0; an A,
 * RD or WR that is not a 0 or a 1 makes that cycle no access at all, and a CLK or RST that is not, no edge or no reset;
 * the face says so.
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class GameBoySystemBehavior implements Behavior {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int ADDRESS = 2;
    static final int DATA_OUT = 3;
    static final int READ = 4;
    static final int WRITE = 5;
    static final int DATA_IN = 6;
    static final int INTERRUPTS = 7;
    static final int ACKNOWLEDGE = 8;
    static final int REQUESTS = 9;
    static final int BUTTONS = 10;
    static final int DIVIDER_TICK = 11;
    static final int BIOS = 12;
    static final int BOOT = 13;

    /** The outputs move this many units after the edge: the core still reads DI of the cycle at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int DATA_WIDTH = 8;
    private static final int UNDEFINED = -1;
    private static final long STATE_BYTES = 300;
    /** The address of a cycle that made no access: no register is there. */
    private static final int NO_ADDRESS = -1;

    private final GameBoySystem system = new GameBoySystem();
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    /** INT as it was at the last change: a bit that goes 0 to 1 is a request. */
    private int previousRequests;
    private boolean started;
    private int buttons;
    private boolean clockUndefined;
    private boolean resetUndefined;
    private boolean accessUndefined;
    private VisibleState visibleState;

    @Override
    public void initialize(BehaviorContext context) {
        edge.start(context.input(CLOCK));
        clockUndefined = isUndefinedClock(context);
        previousRequests = numberOf(context, REQUESTS);
        buttons = numberOf(context, BUTTONS);
        system.reset(bit(context, BOOT) == 1);
        driveOutputs(context, 0);
        driveData(context, 0);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        switch (pinIndex) {
            case CLOCK -> clockChanged(context);
            case REQUESTS -> requestsChanged(context);
            case BOOT -> bootChanged(context);
            case BUTTONS -> {
                buttons = numberOf(context, BUTTONS);
                visibleState = null;
                driveData(context, 0);
            }
            case ADDRESS, READ -> driveData(context, 0);
            default -> {
                // DO, WR, IACK and RST are taken at the edge
            }
        }
    }

    private void clockChanged(BehaviorContext context) {
        boolean undefined = isUndefinedClock(context);
        if (undefined != clockUndefined) {
            clockUndefined = undefined;
            visibleState = null;
        }
        if (edge.step(context.input(CLOCK))) {
            atEdge(context);
        }
    }

    /** CLK is a problem when something drives it and it is neither 0 nor 1; a pin nobody drives is just free. */
    private static boolean isUndefinedClock(BehaviorContext context) {
        return !context.input(CLOCK).isFullyDefined() && context.isDriven(CLOCK);
    }

    private void requestsChanged(BehaviorContext context) {
        int requests = numberOf(context, REQUESTS);
        system.requestInterrupts(requests & ~previousRequests);
        previousRequests = requests;
        visibleState = null;
    }

    private void bootChanged(BehaviorContext context) {
        if (!started) {
            system.reset(bit(context, BOOT) == 1);
            visibleState = null;
            driveOutputs(context, 0);
        }
    }

    private void atEdge(BehaviorContext context) {
        int reset = bit(context, RESET);
        resetUndefined = reset == UNDEFINED;
        started = true;
        if (reset == 1) {
            system.reset(bit(context, BOOT) == 1);
            accessUndefined = false;
        } else {
            system.step(cycle(context));
        }
        visibleState = null;
        driveOutputs(context, OUTPUT_DELAY);
        driveData(context, OUTPUT_DELAY);
    }

    /**
     * What the pins say at this edge. RD or WR in Z is no strobe: the core lets the bus go during the DMA, and that is
     * no access, not a problem. An undefined RD or WR, or an undefined A while one of them asks for an access, leaves
     * no access and is a problem.
     */
    private Cycle cycle(BehaviorContext context) {
        long address = bits(context, ADDRESS);
        int read = strobe(context, READ);
        int write = strobe(context, WRITE);
        boolean strobesUndefined = read == UNDEFINED || write == UNDEFINED;
        accessUndefined = strobesUndefined || read != write && address == UNDEFINED;
        boolean access = !accessUndefined && read != write;
        return new Cycle(access ? (int) address : NO_ADDRESS, numberOf(context, DATA_OUT),
                access && read == 1, access && write == 1, numberOf(context, ACKNOWLEDGE),
                numberOf(context, BUTTONS));
    }

    private void driveOutputs(BehaviorContext context, long delay) {
        context.drive(INTERRUPTS, Value.of(GameBoySystem.FLAG_COUNT, system.interruptFlags()), delay);
        context.drive(DIVIDER_TICK, Value.of(system.divTick() == 1), delay);
        context.drive(BIOS, Value.of(system.biosOn()), delay);
    }

    /** DI: the register at A on a read of the part's addresses, Z in every other case. */
    private void driveData(BehaviorContext context, long delay) {
        long address = bits(context, ADDRESS);
        boolean answering = bit(context, READ) == 1 && address != UNDEFINED && GameBoySystem.answers((int) address);
        context.drive(DATA_IN, answering ? Value.of(DATA_WIDTH, system.read((int) address, buttons))
                : Value.highImpedance(DATA_WIDTH), delay);
    }

    /** A 1-bit input as 0 or 1: unconnected counts as 0, anything else that is not a 0 or a 1 is {@link #UNDEFINED}. */
    private static int bit(BehaviorContext context, int pinIndex) {
        return (int) bits(context, pinIndex);
    }

    /** RD or WR: 0 when nobody drives it or it is in Z (a bus let go), else its bit or {@link #UNDEFINED}. */
    private static int strobe(BehaviorContext context, int pinIndex) {
        return context.input(pinIndex).isFullyHighImpedance() ? 0 : bit(context, pinIndex);
    }

    /** An input pin's number as an int, 0 when it is unconnected or not a defined number. */
    private static int numberOf(BehaviorContext context, int pinIndex) {
        return (int) Math.max(0, bits(context, pinIndex));
    }

    /** An input pin's number: unconnected counts as 0, a Z, conflict or part-Z value is {@link #UNDEFINED}. */
    private static long bits(BehaviorContext context, int pinIndex) {
        Value value = context.input(pinIndex);
        if (value.isFullyDefined()) {
            return value.bits();
        }
        return value.isFullyHighImpedance() && !context.isDriven(pinIndex) ? 0 : UNDEFINED;
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(GameBoySystem.State system, Value previousClock, int previousRequests, boolean started, int buttons,
                 boolean clockUndefined, boolean resetUndefined, boolean accessUndefined) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(system.state(), edge.previousClock(), previousRequests, started, buttons, clockUndefined,
                resetUndefined, accessUndefined);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        system.restore(state.system());
        edge.restorePreviousClock(state.previousClock());
        previousRequests = state.previousRequests();
        started = state.started();
        buttons = state.buttons();
        clockUndefined = state.clockUndefined();
        resetUndefined = state.resetUndefined();
        accessUndefined = state.accessUndefined();
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoySystemState(system.state(), buttons, clockUndefined, resetUndefined,
                    accessUndefined);
            visibleState = shown;
        }
        return shown;
    }

    /**
     * What is wrong with this part now, for the Problemas list: the inputs it read as something else than a 0 or a 1.
     * {@code componentId} is the part's id in the flat circuit.
     */
    public List<GameBoySystemProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoySystemProblem> problems = new ArrayList<>();
        if (clockUndefined) {
            problems.add(GameBoySystemProblem.of(componentId, GameBoySystemProblem.Cause.UNDEFINED_CLOCK));
        }
        if (resetUndefined) {
            problems.add(GameBoySystemProblem.of(componentId, GameBoySystemProblem.Cause.UNDEFINED_RESET));
        }
        if (accessUndefined) {
            problems.add(GameBoySystemProblem.of(componentId, GameBoySystemProblem.Cause.UNDEFINED_ACCESS));
        }
        return problems;
    }
}
