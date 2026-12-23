package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static cl.almejo.vsim.core.component.standard.GameBoyBusPins.bit;
import static cl.almejo.vsim.core.component.standard.GameBoyBusPins.bits;
import static cl.almejo.vsim.core.component.standard.GameBoyBusPins.numberOf;

/**
 * The «Cartucho Game Boy» while simulating, on the bus the core drives, with the timing of the system and the
 * memories: DO is combinational (the byte of {@link GameBoyCartridge#read} at A while RD = 1 and A is one of the
 * cartridge's, Z otherwise); after an edge it moves one unit later, so the core still reads the old byte at the
 * edge. A write (WR = 1) is taken at the rising edge: to the controller's registers or, when enabled, to the RAM.
 * RST = 1 at an edge puts the controller's registers back (the RAM keeps its bytes, as a battery would) and that
 * edge's write is lost. RD or WR in Z is a bus let go (the DMA), not an access; an undefined strobe, or an undefined A
 * while one of them asks for an access, makes the cycle no access and is a problem, like the system's.
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class GameBoyCartridgeBehavior implements Behavior {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int ADDRESS = 2;
    static final int DATA_IN = 3;
    static final int READ = 4;
    static final int WRITE = 5;
    static final int DATA_OUT = 6;

    /** DO moves this many units after the edge: the core still reads the byte of the cycle at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int DATA_WIDTH = 8;
    private static final int UNDEFINED = GameBoyBusPins.UNDEFINED;
    private static final long STATE_BYTES = 300;
    /** The image ends before this part of the size the header gives: it is a problem. */
    private static final int SHORT_DIVISOR = 2;

    private final GameBoyCartridge cartridge;
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    private final boolean noImage;
    private final boolean shorterThanHeader;
    private boolean clockUndefined;
    private boolean resetUndefined;
    private boolean accessUndefined;
    private VisibleState visibleState;

    GameBoyCartridgeBehavior(byte[] image, GameBoyCartridge.Choice choice) {
        this.cartridge = new GameBoyCartridge(image, choice);
        this.noImage = image.length == 0;
        GameBoyCartridge.Header header = cartridge.header();
        this.shorterThanHeader = !noImage && header.present() && header.romBytes() > 0
                && (long) image.length * SHORT_DIVISOR <= header.romBytes();
    }

    @Override
    public void initialize(BehaviorContext context) {
        edge.start(context.input(CLOCK));
        clockUndefined = GameBoyBusPins.isUndefinedClock(context, CLOCK);
        driveData(context, 0);
    }

    /** The clean fall of CLK changes nothing: the part acts on the rise, and Z or a conflict is always told. */
    @Override
    public Optional<ClockStep> ignoredStep(int pinIndex) {
        return edge.ignoredStep(pinIndex, CLOCK);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        switch (pinIndex) {
            case CLOCK -> clockChanged(context);
            case ADDRESS, READ -> driveData(context, 0);
            default -> {
                // DI, WR and RST are taken at the edge
            }
        }
    }

    private void clockChanged(BehaviorContext context) {
        boolean undefined = GameBoyBusPins.isUndefinedClock(context, CLOCK);
        if (undefined != clockUndefined) {
            clockUndefined = undefined;
            visibleState = null;
        }
        if (edge.step(context.input(CLOCK))) {
            atEdge(context);
        }
    }

    private void atEdge(BehaviorContext context) {
        int reset = bit(context, RESET);
        resetUndefined = reset == UNDEFINED;
        if (reset == 1) {
            cartridge.resetRegisters();
            accessUndefined = false;
        } else {
            access(context);
        }
        visibleState = null;
        driveData(context, OUTPUT_DELAY);
    }

    /** The access the pins ask for at this edge; only a write does anything (a read changes nothing). */
    private void access(BehaviorContext context) {
        GameBoyBusPins.Access access = GameBoyBusPins.access(context, ADDRESS, READ, WRITE);
        accessUndefined = access.undefined();
        if (access.write() && GameBoyCartridge.answers(access.address())) {
            cartridge.write(access.address(), numberOf(context, DATA_IN));
        }
    }

    /** DO: the byte at A on a read of the cartridge's addresses, Z in every other case. */
    private void driveData(BehaviorContext context, long delay) {
        // RD first: it is one bit, and A is read only for a read
        long address = bit(context, READ) == 1 ? bits(context, ADDRESS) : UNDEFINED;
        boolean answering = address != UNDEFINED && GameBoyCartridge.answers((int) address);
        context.drive(DATA_OUT, answering ? Value.of(DATA_WIDTH, cartridge.read((int) address))
                : Value.highImpedance(DATA_WIDTH), delay);
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(GameBoyCartridge.State cartridge, Value previousClock, boolean clockUndefined,
                 boolean resetUndefined, boolean accessUndefined, long ramBytes) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES + ramBytes;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(cartridge.state(), edge.previousClock(), clockUndefined, resetUndefined,
                accessUndefined, cartridge.ramBytes());
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        cartridge.restore(state.cartridge());
        edge.restorePreviousClock(state.previousClock());
        clockUndefined = state.clockUndefined();
        resetUndefined = state.resetUndefined();
        accessUndefined = state.accessUndefined();
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoyCartridgeState(cartridge.shown(), clockUndefined, resetUndefined,
                    accessUndefined, noImage);
            visibleState = shown;
        }
        return shown;
    }

    /** What is wrong with this part now, for the Problemas list. {@code componentId} is its id in the flat circuit. */
    public List<GameBoyCartridgeProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoyCartridgeProblem> problems = new ArrayList<>();
        addIf(problems, componentId, noImage, GameBoyCartridgeProblem.Cause.NO_IMAGE);
        addIf(problems, componentId, cartridge.controller() == GameBoyCartridge.Controller.UNSUPPORTED,
                GameBoyCartridgeProblem.Cause.UNSUPPORTED_CONTROLLER);
        addIf(problems, componentId, shorterThanHeader, GameBoyCartridgeProblem.Cause.SHORTER_THAN_HEADER);
        addIf(problems, componentId, clockUndefined, GameBoyCartridgeProblem.Cause.UNDEFINED_CLOCK);
        addIf(problems, componentId, resetUndefined, GameBoyCartridgeProblem.Cause.UNDEFINED_RESET);
        addIf(problems, componentId, accessUndefined, GameBoyCartridgeProblem.Cause.UNDEFINED_ACCESS);
        return problems;
    }

    private static void addIf(List<GameBoyCartridgeProblem> problems, String componentId, boolean condition,
                              GameBoyCartridgeProblem.Cause cause) {
        if (condition) {
            problems.add(GameBoyCartridgeProblem.of(componentId, cause));
        }
    }
}
