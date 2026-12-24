package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyMap;
import cl.almejo.vsim.core.computer.gameboy.GameBoySound;
import cl.almejo.vsim.core.computer.gameboy.GameBoySystem;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoOutput;
import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.GameBoyPartProblem;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.core.simulation.ProblemSource;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The «DMG-CPU» while simulating: the four machines of the loose Game Boy parts ({@link CoreCycle}, {@link VideoCycle},
 * {@link GameBoySystem} and {@link GameBoySound}) with no pins between them, one machine cycle per rising edge of
 * {@code CLK} (spec 2026-12-23-dmg-cpu §3, §4). It does at each edge exactly what the four parts do on one bus.
 *
 * <p>There every part reads, at the edge, the values from before it, and what it puts out arrives one unit later. Here
 * the cycle that ends is taken first (the announced access, its answer, IACK and the divider's tick, all as they
 * were), and what a machine tells another is handed over after both ran. The order is in
 * {@link #atEdge}.
 *
 * <p>Outside there are only the cartridge and the work RAM ({@link GameBoyMap#isOutsideTheChip}): RD and WR are 1 for
 * their addresses alone, while A shows every address. Nobody's addresses are «Lectura sin respuesta», and DI does not
 * count for them. The DMA puts its addresses on A, with RD = 1 when it copies from outside. RST = 1 drops RD and WR one
 * unit later and restarts the chip at the next edge. Unconnected CLK, RST and BOT count as 0; the ones that are not a 0
 * or a 1 are the same problems as in the loose parts.
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class DmgCpuBehavior implements Behavior, ProblemSource {

    static final int CLOCK = 0;
    static final int RESET = 1;
    static final int BUTTONS = 2;
    static final int ADDRESS = 3;
    static final int DATA_OUT = 4;
    static final int READ = 5;
    static final int WRITE = 6;
    static final int DATA_IN = 7;
    static final int CHIP_SELECT = 8;
    static final int PIXELS = 9;
    static final int WRITE_ENABLE = 10;
    static final int HOME = 11;

    /** The outputs move this many units after the edge: a memory on the same clock still sees the old ones at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    private static final int PIXELS_WIDTH = 16;
    private static final int NONE = GameBoyVideoOutput.NONE;
    /** A pin whose last value is not known (at the start and after going back): it is driven whatever its value. */
    private static final int UNKNOWN = -2;
    /** Rough bytes of a state besides the VRAM and OAM pages it does not share: most are the sound's scopes. */
    private static final long STATE_BYTES = 3_000;

    private final Sm83Options options;
    private final CoreCycle core;
    private final VideoCycle video = new VideoCycle();
    private final GameBoySystem system = new GameBoySystem();
    private final GameBoySound sound = new GameBoySound();
    private final GameBoyClock clock = new GameBoyClock(CLOCK);
    private final Answer answer = new Answer();
    private int buttons;
    private boolean resetUndefined;
    /** The chip goes on from the one it replaces ({@link #adoptStateFrom}): it does not start again. */
    private boolean adopted;
    /** What A, DO and D were last given, so an edge drives only those that changed. */
    private int drivenAddress = UNKNOWN;
    private int drivenDataOut = UNKNOWN;
    private int drivenPixels = UNKNOWN;
    private VisibleState visibleState;

    DmgCpuBehavior(Map<String, Object> parameters) {
        options = DmgCpuTypes.coreOptions(parameters);
        core = new CoreCycle(options);
        system.reset(false);
    }

    @Override
    public void initialize(BehaviorContext context) {
        if (!adopted) {
            clock.start(context);
            core.announce(0, false);
        }
        adopted = false;
        buttons = GameBoyBusPins.numberOf(context, BUTTONS);
        drive(context, 0);
    }

    /**
     * «Cara» changes the part's size and nothing of what it does: the chip goes on where it was. With another
     * «Lectura sin respuesta» it is another chip, and starts again.
     */
    @Override
    public void adoptStateFrom(Behavior previous) {
        if (previous instanceof DmgCpuBehavior chip && chip.options.equals(options)) {
            restoreState(chip.saveState());
            adopted = true;
        }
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
            case RESET -> driveStrobes(context, OUTPUT_DELAY);
            case BUTTONS -> {
                buttons = GameBoyBusPins.numberOf(context, BUTTONS);
                visibleState = null;
            }
            default -> {
                // DI is taken at the edge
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

    /**
     * One machine cycle. The video, the system and the sound run with the access of the cycle that ends; then what one
     * tells another arrives, as over the wire one unit after the edge: the video's new requests (the system counts them
     * at the next edge) and the fall of the divider's tick (the sound's frame sequencer), which a reset can cause too.
     * The core comes last: it announces its next cycle with the interrupt flags and the bus as this edge leaves them, so
     * an interrupt asked for by writing IF is served before the instruction that follows.
     */
    private void atEdge(BehaviorContext context) {
        int reset = GameBoyBusPins.bit(context, RESET);
        resetUndefined = reset == GameBoyBusPins.UNDEFINED;
        int requestsBefore = video.output().interrupts();
        boolean tickBefore = system.divTick() == 1;
        if (reset == 1) {
            video.reset();
            system.reset(false);
            sound.reset();
            core.reset();
        } else {
            runCycle(context);
        }
        system.requestInterrupts(video.output().interrupts() & ~requestsBefore);
        if (tickBefore && system.divTick() == 0) {
            sound.divFell();
        }
        core.announce(system.interruptFlags(), video.output().dmaActive());
        visibleState = null;
        drive(context, OUTPUT_DELAY);
    }

    /** The cycle the core announced at the edge before, in the four machines. */
    private void runCycle(BehaviorContext context) {
        boolean read = core.reads(false);
        boolean write = core.writes(false);
        Sm83Access access = core.access();
        int address = read || write ? access.address() : NONE;
        int written = write ? access.value() : 0;
        if (read) {
            // before any machine moves on: the byte is the one of the cycle that ends
            answer.data = answerAt(context, address);
        }
        int dmaByte = video.wantsDmaByte() ? dmaByte(context) : 0;
        video.edge(address, read, write, written, dmaByte);
        system.step(new GameBoySystem.Cycle(address, written, read, write, core.interruptTaken(), buttons));
        if (write && GameBoySound.answers(address)) {
            sound.write(address, written);
        }
        sound.step();
        core.edge(answer);
    }

    /** What the core reads at {@code address}: from the machine that has it, from DI, or from nobody. */
    private int answerAt(BehaviorContext context, int address) {
        if (GameBoyMap.isOutsideTheChip(address)) {
            return GameBoyBusPins.answerOn(context.input(DATA_IN));
        }
        if (GameBoyMap.isVideo(address)) {
            return video.read(address);
        }
        if (GameBoySystem.answers(address)) {
            return system.read(address, buttons);
        }
        return GameBoySound.answers(address) ? sound.read(address) : Sm83Bus.UNANSWERED;
    }

    /** What the DMA reads at its address, one that is not the video's: from DI, or from nobody. */
    private int dmaByte(BehaviorContext context) {
        return GameBoyMap.isOutsideTheChip(video.output().dmaAddress())
                ? GameBoyBusPins.dmaByteOn(context.input(DATA_IN)) : VideoCycle.DMA_UNANSWERED;
    }

    /** Every output for the cycle that starts. */
    private void drive(BehaviorContext context, long delay) {
        GameBoyVideoOutput output = video.output();
        int address = shownAddress();
        if (address != drivenAddress) {
            drivenAddress = address;
            context.drive(ADDRESS, Value.of(ADDRESS_WIDTH, address), delay);
            context.drive(CHIP_SELECT, Value.of(GameBoyMap.isWorkRam(address)), delay);
        }
        Sm83Access access = core.access();
        int dataOut = !core.released() && access.kind() == Sm83Access.Kind.WRITE ? access.value() : 0;
        if (dataOut != drivenDataOut) {
            drivenDataOut = dataOut;
            context.drive(DATA_OUT, Value.of(DATA_WIDTH, dataOut), delay);
        }
        driveStrobes(context, delay);
        if (output.pixels() != drivenPixels) {
            drivenPixels = output.pixels();
            boolean writing = output.pixels() != NONE;
            context.drive(PIXELS, Value.of(PIXELS_WIDTH, writing ? output.pixels() : 0), delay);
            context.drive(WRITE_ENABLE, Value.of(writing), delay);
        }
        context.drive(HOME, Value.of(output.frameStart()), delay);
    }

    /** A: the DMA's address while it copies, from inside too, else the core's. */
    private int shownAddress() {
        int copied = video.output().dmaAddress();
        return copied != NONE ? copied : core.access().address();
    }

    /**
     * RD and WR: 1 only for the cartridge's and the work RAM's addresses, so nothing outside answers or takes what is
     * not for it; the DMA reads and never writes. 0 with RST = 1, as {@link CoreCycle#reads} says.
     */
    private void driveStrobes(BehaviorContext context, long delay) {
        boolean resetting = GameBoyBusPins.bit(context, RESET) == 1;
        boolean outside = GameBoyMap.isOutsideTheChip(shownAddress());
        boolean copying = !resetting && video.output().dmaAddress() != NONE;
        context.drive(READ, Value.of(outside && (copying || core.reads(resetting))), delay);
        context.drive(WRITE, Value.of(outside && core.writes(resetting)), delay);
    }

    /** The bus the core reads at the edge: the answer worked out before the machines moved on. One for all edges. */
    private static final class Answer implements Sm83Bus {

        private int data;

        @Override
        public int read(int address) {
            return data;
        }

        @Override
        public void write(int address, int value) {
            // the write was announced: the machine or the memory that has the address took it already
        }
    }

    @Override
    public Optional<InstructionProgress> instructionProgress() {
        return Optional.of(core.instructionProgress());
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

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(CoreCycle.Snapshot core, VideoCycle.Snapshot video, GameBoySystem.State system,
                 GameBoySound.State sound, int buttons, Value previousClock, boolean clockUndefined,
                 boolean resetUndefined) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES + video.video().vram().freshBytes() + video.video().oam().freshBytes();
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(core.save(), video.save(), system.state(), sound.state(), buttons, clock.previousClock(),
                clock.undefined(), resetUndefined);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        core.restore(state.core());
        video.restore(state.video());
        system.restore(state.system());
        sound.restore(state.sound());
        buttons = state.buttons();
        clock.restore(state.previousClock(), state.clockUndefined());
        resetUndefined = state.resetUndefined();
        drivenAddress = UNKNOWN;
        drivenDataOut = UNKNOWN;
        drivenPixels = UNKNOWN;
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.DmgCpuState(
                    new VisibleState.GameBoyCoreState(core.state(), core.changed(), core.access(), clock.undefined(),
                            resetUndefined, false, core.released(), false),
                    new VisibleState.GameBoyVideoPartState(video.last(), video.output().interrupts(),
                            video.videoState()),
                    new VisibleState.GameBoySystemState(system.state(), buttons, clock.undefined(), resetUndefined,
                            false),
                    new VisibleState.GameBoySoundState(sound.state(), clock.undefined(), resetUndefined, false,
                            false));
            visibleState = shown;
        }
        return shown;
    }

    /**
     * What is wrong with this part now, for the Problemas list: what each block says, as its loose part does.
     * {@code componentId} is the part's id in the flat circuit.
     */
    @Override
    public List<GameBoyPartProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoyPartProblem> problems = new ArrayList<>(core.problems(componentId));
        problems.addAll(video.problems(componentId));
        if (clock.undefined()) {
            problems.add(GameBoyCoreProblem.ofInput(componentId, GameBoyCoreProblem.Cause.UNDEFINED_CLOCK));
            problems.add(GameBoySystemProblem.of(componentId, GameBoySystemProblem.Cause.UNDEFINED_CLOCK));
            problems.add(GameBoySoundProblem.of(componentId, GameBoySoundProblem.Cause.UNDEFINED_CLOCK));
        }
        if (resetUndefined) {
            problems.add(GameBoyCoreProblem.ofInput(componentId, GameBoyCoreProblem.Cause.UNDEFINED_RESET));
            problems.add(GameBoySystemProblem.of(componentId, GameBoySystemProblem.Cause.UNDEFINED_RESET));
            problems.add(GameBoySoundProblem.of(componentId, GameBoySoundProblem.Cause.UNDEFINED_RESET));
        }
        return problems;
    }
}
