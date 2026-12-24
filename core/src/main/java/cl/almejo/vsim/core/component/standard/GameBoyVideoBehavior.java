package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyMap;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoOutput;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import cl.almejo.vsim.core.simulation.ProblemSource;
import cl.almejo.vsim.core.value.Value;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The «Video Game Boy» while simulating: its pins around a {@link VideoCycle}, one machine cycle per rising edge of
 * {@code CLK}, on the bus contract of the core and the memories (spec 2026-12-21-video-y-sistema §3).
 *
 * <p>As a slave it decodes its own addresses ({@link GameBoyMap}): while RD = 1 and A is one of them it drives DI
 * with the byte, the moment A or RD change (as a memory's Q follows its A), else DI is Z. At the edge it takes WR, A,
 * DO of the cycle that ends. Its outputs move one unit after the edge, so a «Pantalla de píxeles» on the same clock
 * takes D, WE and INI at the next edge.
 *
 * <p>As a master, during the DMA: it raises DMA, leaves A free for one cycle (the core lets go of the bus), then
 * drives A with the 160 addresses and takes DI at the next edge each time; then it releases A and lowers DMA. RD goes
 * with A: 1 for an address of the cartridge or the work RAM ({@link GameBoyMap#isOutsideTheChip}), so they answer as
 * they answer the processor; Z for its own bytes, which it reads inside, and for the rest, which stay unanswered. A
 * byte that is Z, in conflict or undefined is shown as a problem. RST = 1 at an edge starts the video again;
 * unconnected RD, WR and RST count as 0.
 *
 * <p>Belongs to the simulation thread; the UI sees it through {@link #visibleState()}.
 */
public final class GameBoyVideoBehavior implements Behavior, ProblemSource {

    static final int ADDRESS = 0;
    static final int DATA_IN = 1;
    static final int DATA_OUT = 2;
    static final int READ = 3;
    static final int WRITE = 4;
    static final int DMA = 5;
    static final int PIXELS = 6;
    static final int WRITE_ENABLE = 7;
    static final int HOME = 8;
    static final int INTERRUPTS = 9;
    static final int CLOCK = 10;
    static final int RESET = 11;

    /** The outputs move this many units after the edge: a part on the same clock still sees the old ones at it. */
    static final long OUTPUT_DELAY = 1;
    private static final int ADDRESS_WIDTH = 16;
    private static final int DATA_WIDTH = 8;
    private static final int PIXELS_WIDTH = 16;
    private static final int INTERRUPT_WIDTH = 2;
    private static final int UNREADABLE = 0xFF;
    private static final int NONE = GameBoyVideoOutput.NONE;
    /** Rough bytes of a state besides the VRAM and OAM pages it does not share. */
    private static final long STATE_BYTES = 400;

    private final VideoCycle cycle = new VideoCycle();
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    /**
     * The outputs the pins were last given, so an edge drives only those that changed; null when not known (at the
     * start and after going back), and then every pin is driven. One edge's drives land before the next edge.
     */
    private GameBoyVideoOutput driven;
    private VisibleState visibleState;

    @Override
    public void initialize(BehaviorContext context) {
        edge.start(context.input(CLOCK));
        driven = null;
        drive(context, 0);
    }

    /** The clean fall of CLK changes nothing: the part acts on the rise, and Z or a conflict is always told. */
    @Override
    public Optional<ClockStep> ignoredStep(int pinIndex) {
        return edge.ignoredStep(pinIndex, CLOCK);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        if (pinIndex == CLOCK) {
            if (edge.step(context.input(CLOCK))) {
                atEdge(context);
            }
        } else if (pinIndex == ADDRESS || pinIndex == READ) {
            answer(context, OUTPUT_DELAY);
        }
    }

    private void atEdge(BehaviorContext context) {
        if (bit(context, RESET)) {
            cycle.reset();
        } else {
            clockTheVideo(context);
        }
        visibleState = null;
        drive(context, OUTPUT_DELAY);
    }

    /** Reads what the edge needs from the pins: the DMA's byte, or the processor's access while DMA has no address. */
    private void clockTheVideo(BehaviorContext context) {
        int dmaByte = cycle.wantsDmaByte() ? GameBoyBusPins.dmaByteOn(context.input(DATA_IN)) : 0;
        int address = cycle.output().dmaAddress() == NONE ? ownAddress(context) : NONE;
        boolean write = address != NONE && bit(context, WRITE);
        boolean read = address != NONE && !write && bit(context, READ);
        cycle.edge(address, read, write, write ? writtenByte(context) : 0, dmaByte);
    }

    /** What DO holds, FF when it is not a byte. */
    private static int writtenByte(BehaviorContext context) {
        Value data = context.input(DATA_OUT);
        return data.isFullyDefined() ? (int) data.bits() : UNREADABLE;
    }

    /** A, when RD or WR may be for the video: an address of its own, fully defined; else {@link #NONE}. */
    private static int ownAddress(BehaviorContext context) {
        Value address = context.input(ADDRESS);
        if (!address.isFullyDefined() || !GameBoyMap.isVideo((int) address.bits())) {
            return NONE;
        }
        return (int) address.bits();
    }

    /** Every output for the cycle that starts, and DI for the processor's read. */
    private void drive(BehaviorContext context, long delay) {
        GameBoyVideoOutput output = cycle.output();
        GameBoyVideoOutput before = driven;
        driven = output;
        if (before == null || before.dmaActive() != output.dmaActive()) {
            context.drive(DMA, Value.of(output.dmaActive()), delay);
        }
        if (before == null || before.dmaAddress() != output.dmaAddress()) {
            context.drive(ADDRESS, output.dmaAddress() == NONE ? Value.highImpedance(ADDRESS_WIDTH)
                    : Value.of(ADDRESS_WIDTH, output.dmaAddress()), delay);
            context.drive(READ, GameBoyMap.isOutsideTheChip(output.dmaAddress()) ? Value.ONE
                    : Value.highImpedance(1), delay);
        }
        if (before == null || before.pixels() != output.pixels()) {
            boolean writing = output.pixels() != NONE;
            context.drive(PIXELS, Value.of(PIXELS_WIDTH, writing ? output.pixels() : 0), delay);
            context.drive(WRITE_ENABLE, Value.of(writing), delay);
        }
        if (before == null || before.frameStart() != output.frameStart()) {
            context.drive(HOME, Value.of(output.frameStart()), delay);
        }
        if (before == null || before.interrupts() != output.interrupts()) {
            context.drive(INTERRUPTS, Value.of(INTERRUPT_WIDTH, output.interrupts()), delay);
        }
        answer(context, delay);
    }

    /** DI: the byte while RD = 1 and A is the video's (and the DMA does not have the bus), else Z. */
    private void answer(BehaviorContext context, long delay) {
        GameBoyVideoOutput output = cycle.output();
        // RD first: it is one bit, and most of the time the address is someone else's anyway
        int address = output.dmaActive() || !bit(context, READ) ? NONE : ownAddress(context);
        boolean answering = address != NONE;
        context.drive(DATA_IN, answering ? Value.of(DATA_WIDTH, cycle.read(address))
                : Value.highImpedance(DATA_WIDTH), delay);
    }

    /** A 1-bit input that is 1; unconnected, Z or undefined counts as 0. */
    private static boolean bit(BehaviorContext context, int pinIndex) {
        Value value = context.input(pinIndex);
        return value.isFullyDefined() && value.bits() == 1;
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(VideoCycle.Snapshot cycle, Value previousClock) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES + cycle.video().vram().freshBytes() + cycle.video().oam().freshBytes();
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(cycle.save(), edge.previousClock());
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        cycle.restore(state.cycle());
        edge.restorePreviousClock(state.previousClock());
        driven = null;
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoyVideoPartState(cycle.last(), cycle.output().interrupts(),
                    cycle.videoState());
            visibleState = shown;
        }
        return shown;
    }

    /** What is wrong with this part now, for the Problemas list; {@code componentId} is its id in the flat circuit. */
    @Override
    public List<GameBoyVideoProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        return cycle.problems(componentId);
    }
}
