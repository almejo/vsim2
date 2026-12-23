package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The «Sonido Game Boy» while simulating: one machine cycle of {@link GameBoySound} per rising edge of {@code CLK}, on
 * the bus the core drives (the timing of the system: after an edge the master puts A, DO, RD and WR; the part answers
 * DI during the cycle; at the next edge it takes DO and runs that cycle). DI is the register at A while RD = 1 on
 * FF10–FF3F, Z otherwise; a write is taken at the rising edge with WR = 1. The falling edge of DIV, which the system
 * drives, is one tick of the frame sequencer. RST = 1 at an edge restarts the chip.
 *
 * <p>Unconnected inputs count as 0; an A, RD or WR that is not a 0 or a 1 makes that cycle no access at all, and a CLK,
 * RST or DIV that is not, no edge, no reset or no tick; the face says so. The samples the chip makes are handed over
 * with {@link #takeSoundFrames()}; what nobody takes is dropped.
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class GameBoySoundBehavior implements Behavior {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int ADDRESS = 2;
    static final int DATA_OUT = 3;
    static final int READ = 4;
    static final int WRITE = 5;
    static final int DATA_IN = 6;
    static final int DIVIDER = 7;

    /** DI moves this many units after the edge: the core still reads DI of the cycle at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int DATA_WIDTH = 8;
    private static final long STATE_BYTES = 2_000;

    private final GameBoySound sound = new GameBoySound();
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    private boolean previousDivider;
    private boolean clockUndefined;
    private boolean resetUndefined;
    private boolean dividerUndefined;
    private boolean accessUndefined;
    private VisibleState visibleState;

    @Override
    public void initialize(BehaviorContext context) {
        edge.start(context.input(CLOCK));
        clockUndefined = isUndefined(context, CLOCK);
        dividerUndefined = isUndefined(context, DIVIDER);
        previousDivider = GameBoyBusPins.bit(context, DIVIDER) == 1;
        sound.reset();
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
            case DIVIDER -> dividerChanged(context);
            case ADDRESS, READ -> driveData(context, 0);
            default -> {
                // DO, WR and RST are taken at the edge
            }
        }
    }

    private void clockChanged(BehaviorContext context) {
        boolean undefined = isUndefined(context, CLOCK);
        if (undefined != clockUndefined) {
            clockUndefined = undefined;
            visibleState = null;
        }
        if (edge.step(context.input(CLOCK))) {
            atEdge(context);
        }
    }

    /** A pin is a problem when something drives it and it is neither 0 nor 1; a pin nobody drives is just free. */
    private static boolean isUndefined(BehaviorContext context, int pinIndex) {
        return !context.input(pinIndex).isFullyDefined() && context.isDriven(pinIndex);
    }

    private void dividerChanged(BehaviorContext context) {
        boolean undefined = isUndefined(context, DIVIDER);
        if (undefined != dividerUndefined) {
            dividerUndefined = undefined;
            visibleState = null;
        }
        int divider = GameBoyBusPins.bit(context, DIVIDER);
        if (divider == GameBoyBusPins.UNDEFINED) {
            return;
        }
        if (previousDivider && divider == 0) {
            sound.divFell();
            visibleState = null;
        }
        previousDivider = divider == 1;
    }

    private void atEdge(BehaviorContext context) {
        int reset = GameBoyBusPins.bit(context, RESET);
        resetUndefined = reset == GameBoyBusPins.UNDEFINED;
        if (reset == 1) {
            sound.reset();
            accessUndefined = false;
        } else {
            access(context);
            sound.step();
        }
        visibleState = null;
        driveData(context, OUTPUT_DELAY);
    }

    /**
     * The write of this cycle. RD or WR in Z is no strobe (the core lets the bus go during the DMA), not a problem. An
     * undefined RD or WR, or an undefined A while one of them asks for an access, makes no access and is a problem.
     */
    private void access(BehaviorContext context) {
        long address = GameBoyBusPins.bits(context, ADDRESS);
        int read = GameBoyBusPins.strobe(context, READ);
        int write = GameBoyBusPins.strobe(context, WRITE);
        accessUndefined = read == GameBoyBusPins.UNDEFINED || write == GameBoyBusPins.UNDEFINED
                || read != write && address == GameBoyBusPins.UNDEFINED;
        if (!accessUndefined && write == 1 && read == 0 && GameBoySound.answers((int) address)) {
            sound.write((int) address, GameBoyBusPins.numberOf(context, DATA_OUT));
        }
    }

    /** DI: the register at A on a read of the part's addresses, Z in every other case. */
    private void driveData(BehaviorContext context, long delay) {
        // RD first: it is one bit, and A is read only for a read
        long address = GameBoyBusPins.bit(context, READ) == 1 ? GameBoyBusPins.bits(context, ADDRESS)
                : GameBoyBusPins.UNDEFINED;
        boolean answering = address != GameBoyBusPins.UNDEFINED && GameBoySound.answers((int) address);
        context.drive(DATA_IN, answering ? Value.of(DATA_WIDTH, sound.read((int) address))
                : Value.highImpedance(DATA_WIDTH), delay);
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(GameBoySound.State sound, Value previousClock, boolean previousDivider, boolean clockUndefined,
                 boolean resetUndefined, boolean dividerUndefined, boolean accessUndefined)
            implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES;
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(sound.state(), edge.previousClock(), previousDivider, clockUndefined, resetUndefined,
                dividerUndefined, accessUndefined);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        sound.restore(state.sound());
        edge.restorePreviousClock(state.previousClock());
        previousDivider = state.previousDivider();
        clockUndefined = state.clockUndefined();
        resetUndefined = state.resetUndefined();
        dividerUndefined = state.dividerUndefined();
        accessUndefined = state.accessUndefined();
        visibleState = null;
    }

    @Override
    public boolean makesSound() {
        return true;
    }

    @Override
    public int[] takeSoundFrames() {
        return sound.takeFrames();
    }

    @Override
    public void discardSoundFrames() {
        sound.discardFrames();
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoySoundState(sound.state(), clockUndefined, resetUndefined,
                    dividerUndefined, accessUndefined);
            visibleState = shown;
        }
        return shown;
    }

    /**
     * What is wrong with this part now, for the Problemas list: the inputs it read as something else than a 0 or a 1.
     * {@code componentId} is the part's id in the flat circuit.
     */
    public List<GameBoySoundProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoySoundProblem> problems = new ArrayList<>();
        if (clockUndefined) {
            problems.add(GameBoySoundProblem.of(componentId, GameBoySoundProblem.Cause.UNDEFINED_CLOCK));
        }
        if (resetUndefined) {
            problems.add(GameBoySoundProblem.of(componentId, GameBoySoundProblem.Cause.UNDEFINED_RESET));
        }
        if (dividerUndefined) {
            problems.add(GameBoySoundProblem.of(componentId, GameBoySoundProblem.Cause.UNDEFINED_DIVIDER));
        }
        if (accessUndefined) {
            problems.add(GameBoySoundProblem.of(componentId, GameBoySoundProblem.Cause.UNDEFINED_ACCESS));
        }
        return problems;
    }
}
