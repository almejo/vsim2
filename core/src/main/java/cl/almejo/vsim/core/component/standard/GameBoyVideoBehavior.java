package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyMap;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoOutput;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoWrite;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
import cl.almejo.vsim.core.simulation.ProblemSource;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The «Video Game Boy» while simulating: one machine cycle of {@link GameBoyVideo} per rising edge of {@code CLK},
 * on the bus contract of the core and the memories (spec 2026-12-21-video-y-sistema §3).
 *
 * <p>As a slave it decodes its own addresses ({@link GameBoyMap}): while RD = 1 and A is one of them it drives DI
 * with the byte, the moment A or RD change (as a memory's Q follows its A), else DI is Z. At the edge it takes the
 * processor's write (WR, A, DO of the cycle that ends) and then moves on one cycle. Its outputs move one unit after
 * the edge, so a «Pantalla de píxeles» on the same clock takes D, WE and INI at the next edge.
 *
 * <p>As a master, during the DMA: it raises DMA, leaves A free for one cycle (the core lets go of the bus), then
 * drives A with the 160 addresses and takes DI at the next edge each time; then it releases A and lowers DMA. RD goes
 * with A: 1 for an address of the cartridge or the work RAM ({@link GameBoyMap#isOutsideTheChip}), so they answer as
 * they answer the processor; Z for its own bytes, which it reads inside, and for the rest, which stay unanswered. A
 * byte that is Z, in conflict or undefined is stored as FF and shown. Warnings (the first blocked access, the DMA's
 * unreadable bytes, the screen turned off outside vertical blank) stay until RST, once each, with their first address.
 * RST = 1 at an edge starts the video again; unconnected RD, WR and RST count as 0.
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
    /** The low byte of a DMA address is the OAM byte it goes to. */
    private static final int LOW_BYTE = 0xFF;
    private static final int NONE = GameBoyVideoOutput.NONE;
    private static final GameBoyVideoOutput QUIET = new GameBoyVideoOutput(NONE, NONE, false, 0, false, NONE, false);
    /** Rough bytes of a state besides the VRAM and OAM pages it does not share. */
    private static final long STATE_BYTES = 400;

    private final GameBoyVideo video = new GameBoyVideo();
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    /** What the pins show since the last edge. */
    private GameBoyVideoOutput output = QUIET;
    private GameBoyVideoEvent last = GameBoyVideoEvent.NONE;
    /**
     * The outputs the pins were last given, so an edge drives only those that changed; null when not known (at the
     * start and after going back), and then every pin is driven. One edge's drives land before the next edge.
     */
    private GameBoyVideoOutput driven;
    /** Each warning's first address, until RST. */
    private Map<GameBoyVideoProblem.Cause, Integer> warnings = Map.of();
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
            video.reset();
            output = QUIET;
            last = GameBoyVideoEvent.NONE;
            warnings = Map.of();
        } else {
            int dmaByte = dmaByte(context);
            GameBoyVideoEvent event = output.dmaAddress() == NONE ? processorAccess(context) : dmaCopy(dmaByte);
            output = video.step(dmaByte);
            event = event != null ? event : eventOf(output);
            last = event != null ? event : last;
        }
        visibleState = null;
        drive(context, OUTPUT_DELAY);
    }

    /** What DI brought for the address the DMA put out in the cycle that ends: FF, and a warning, when unreadable. */
    private int dmaByte(BehaviorContext context) {
        if (output.dmaAddress() == NONE || output.dmaReadsInside()) {
            return 0;
        }
        Value data = context.input(DATA_IN);
        if (data.isFullyDefined()) {
            return (int) data.bits();
        }
        warn(data.isFullyHighImpedance() ? GameBoyVideoProblem.Cause.DMA_UNANSWERED
                : GameBoyVideoProblem.Cause.DMA_UNDEFINED, output.dmaAddress());
        return UNREADABLE;
    }

    /** The processor's access of the cycle that ends, when it was to the video: its event, else null. */
    private GameBoyVideoEvent processorAccess(BehaviorContext context) {
        int address = ownAddress(context);
        if (address == NONE) {
            return null;
        }
        if (bit(context, WRITE)) {
            Value data = context.input(DATA_OUT);
            int value = data.isFullyDefined() ? (int) data.bits() : UNREADABLE;
            GameBoyVideoWrite result = video.write(address, value);
            if (result == GameBoyVideoWrite.BLOCKED) {
                warn(GameBoyVideoProblem.Cause.BLOCKED_ACCESS, address);
            } else if (result == GameBoyVideoWrite.TURNED_OFF_OUTSIDE_VERTICAL_BLANK) {
                warn(GameBoyVideoProblem.Cause.SCREEN_OFF_OUTSIDE_VERTICAL_BLANK, address);
            }
            return GameBoyVideoEvent.of(result == GameBoyVideoWrite.BLOCKED ? GameBoyVideoEvent.Kind.BLOCKED_WRITE
                    : GameBoyVideoEvent.Kind.WRITE, address, value);
        }
        if (!bit(context, READ)) {
            return null;
        }
        if (video.blocks(address)) {
            warn(GameBoyVideoProblem.Cause.BLOCKED_ACCESS, address);
            return GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.BLOCKED_READ, address, video.read(address));
        }
        return GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.READ, address, video.read(address));
    }

    /** The byte the DMA stores at this edge: what DI brought, or the video's own byte when it reads inside. */
    private GameBoyVideoEvent dmaCopy(int dmaByte) {
        int address = output.dmaAddress();
        int value = output.dmaReadsInside() ? video.peek(address) : dmaByte;
        return new GameBoyVideoEvent(GameBoyVideoEvent.Kind.DMA_COPY, address, value,
                GameBoyVideo.OAM_START + (address & LOW_BYTE));
    }

    /** What the video does by itself in the cycle that starts: eight pixels or the frame interrupt; else null. */
    private static GameBoyVideoEvent eventOf(GameBoyVideoOutput now) {
        if (now.pixels() != NONE) {
            return GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.PIXELS, now.pixelColumn(), 0);
        }
        if ((now.interrupts() & GameBoyVideoOutput.FRAME_INTERRUPT) != 0) {
            return GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.FRAME, 0, 1);
        }
        return null;
    }

    private void warn(GameBoyVideoProblem.Cause cause, int address) {
        if (!warnings.containsKey(cause)) {
            Map<GameBoyVideoProblem.Cause, Integer> more = new EnumMap<>(GameBoyVideoProblem.Cause.class);
            more.putAll(warnings);
            more.put(cause, address);
            warnings = Map.copyOf(more);
        }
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
        // RD first: it is one bit, and most of the time the address is someone else's anyway
        int address = output.dmaActive() || !bit(context, READ) ? NONE : ownAddress(context);
        boolean answering = address != NONE;
        context.drive(DATA_IN, answering ? Value.of(DATA_WIDTH, video.read(address))
                : Value.highImpedance(DATA_WIDTH), delay);
    }

    /** A 1-bit input that is 1; unconnected, Z or undefined counts as 0. */
    private static boolean bit(BehaviorContext context, int pinIndex) {
        Value value = context.input(pinIndex);
        return value.isFullyDefined() && value.bits() == 1;
    }

    /** What the part keeps between events; the engine restores the pins and the queue itself. */
    record State(GameBoyVideoState video, Value previousClock, GameBoyVideoOutput output, GameBoyVideoEvent last,
                 Map<GameBoyVideoProblem.Cause, Integer> warnings) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return STATE_BYTES + video.vram().freshBytes() + video.oam().freshBytes();
        }
    }

    @Override
    public BehaviorState saveState() {
        return new State(video.state(), edge.previousClock(), output, last, warnings);
    }

    @Override
    public void restoreState(BehaviorState saved) {
        State state = (State) saved;
        video.restore(state.video());
        edge.restorePreviousClock(state.previousClock());
        output = state.output();
        driven = null;
        last = state.last();
        warnings = state.warnings();
        visibleState = null;
    }

    @Override
    public VisibleState visibleState() {
        VisibleState shown = visibleState;
        if (shown == null) {
            shown = new VisibleState.GameBoyVideoPartState(last, output.interrupts(), video.state());
            visibleState = shown;
        }
        return shown;
    }

    /** What is wrong with this part now, for the Problemas list; {@code componentId} is its id in the flat circuit. */
    @Override
    public List<GameBoyVideoProblem> problems(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        List<GameBoyVideoProblem> problems = new ArrayList<>();
        for (GameBoyVideoProblem.Cause cause : GameBoyVideoProblem.Cause.values()) {
            Integer address = warnings.get(cause);
            if (address != null) {
                problems.add(GameBoyVideoProblem.of(componentId, cause, address));
            }
        }
        return problems;
    }
}
