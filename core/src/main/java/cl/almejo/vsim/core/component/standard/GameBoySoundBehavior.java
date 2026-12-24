package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.simulation.ProblemSource;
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
public final class GameBoySoundBehavior implements Behavior, ProblemSource {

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
    private final GameBoyClock clock = new GameBoyClock(CLOCK);
    private boolean previousDivider;
    private boolean resetUndefined;
    private boolean dividerUndefined;
    private boolean accessUndefined;
    private VisibleState visibleState;

    @Override
    public void initialize(BehaviorContext context) {
        clock.start(context);
        dividerUndefined = GameBoyBusPins.isUndefinedClock(context, DIVIDER);
        previousDivider = GameBoyBusPins.bit(context, DIVIDER) == 1;
        sound.reset();
        driveData(context, 0);
    }

    /** The clean fall of CLK changes nothing: the part acts on the rise, and Z or a conflict is always told. */
    @Override
    public Optional<ClockStep> ignoredStep(int pinIndex) {
        return clock.ignoredStep(pinIndex);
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
        if (clock.readUndefined(context)) {
            visibleState = null;
        }
        if (clock.rose(context)) {
            atEdge(context);
        }
    }

    private void dividerChanged(BehaviorContext context) {
        boolean undefined = GameBoyBusPins.isUndefinedClock(context, DIVIDER);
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

    /** The write of this cycle, if the pins ask for one ({@link GameBoyBusPins#access}). */
    private void access(BehaviorContext context) {
        GameBoyBusPins.Access access = GameBoyBusPins.access(context, ADDRESS, READ, WRITE);
        accessUndefined = access.undefined();
        if (access.write() && GameBoySound.answers(access.address())) {
            sound.write(access.address(), GameBoyBusPins.numberOf(context, DATA_OUT));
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
        return new State(sound.state(), clock.previousClock(), previousDivider, clock.undefined(), resetUndefined,
                dividerUndefined, accessUndefined);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        sound.restore(state.sound());
        clock.restore(state.previousClock(), state.clockUndefined());
        previousDivider = state.previousDivider();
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
            shown = new VisibleState.GameBoySoundState(sound.state(), clock.undefined(), resetUndefined,
                    dividerUndefined, accessUndefined);
            visibleState = shown;
        }
        return shown;
    }

    /**
     * What is wrong with this part now, for the Problemas list: the inputs it read as something else than a 0 or a 1.
     * {@code componentId} is the part's id in the flat circuit.
     */
    @Override
    public List<GameBoySoundProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoySoundProblem> problems = new ArrayList<>();
        if (clock.undefined()) {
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
