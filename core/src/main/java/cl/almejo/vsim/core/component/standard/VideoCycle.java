package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.computer.gameboy.GameBoyMap;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoOutput;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoWrite;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The bus logic of the Game Boy's video, in plain values: one machine cycle of {@link GameBoyVideo} per edge, on the
 * bus contract of the core and the memories (spec 2026-12-21-video-y-sistema §3). It knows nothing of pins; the part
 * that owns it drives them with {@link #output()}.
 *
 * <p>At an edge it takes the processor's access of the cycle that ends and then moves on one cycle. During the DMA it
 * stores the byte of the address it put out in the last cycle; a byte that is unanswered or undefined is stored as FF.
 * Warnings (the first blocked access, the DMA's unreadable bytes, the screen turned off outside vertical blank) stay
 * until {@link #reset}, once each, with their first address. Belongs to the simulation thread.
 */
final class VideoCycle {

    /** {@code dmaByte}: nobody drove the data wires. */
    static final int DMA_UNANSWERED = -1;
    /** {@code dmaByte}: the data wires were in conflict or undefined. */
    static final int DMA_UNDEFINED = -2;

    private static final int UNREADABLE = 0xFF;
    /** The low byte of a DMA address is the OAM byte it goes to. */
    private static final int LOW_BYTE = 0xFF;
    private static final int NONE = GameBoyVideoOutput.NONE;
    private static final GameBoyVideoOutput QUIET = new GameBoyVideoOutput(NONE, NONE, false, 0, false, NONE, false);

    private final GameBoyVideo video = new GameBoyVideo();
    /** What goes on the pins since the last edge. */
    private GameBoyVideoOutput output = QUIET;
    private GameBoyVideoEvent last = GameBoyVideoEvent.NONE;
    /** Each warning's first address, until RST. */
    private Map<GameBoyVideoProblem.Cause, Integer> warnings = Map.of();

    /** RST at this edge: the video starts again. */
    void reset() {
        video.reset();
        output = QUIET;
        last = GameBoyVideoEvent.NONE;
        warnings = Map.of();
    }

    /** Whether the cycle that ends put out a DMA address that the video reads from outside: ask before the edge. */
    boolean wantsDmaByte() {
        return output.dmaAddress() != NONE && !output.dmaReadsInside();
    }

    /**
     * One edge. The processor's access of the cycle that ends does not count while the DMA has an address out.
     *
     * @param address what the processor had on the address bus, or {@link GameBoyVideoOutput#NONE}; one that is not the
     *                video's is no access to it
     * @param read    whether it read
     * @param write   whether it wrote (wins over {@code read})
     * @param value   the byte it wrote, FF when it could not be read; only used on a write
     * @param dmaByte only used when {@link #wantsDmaByte()}: the byte, {@link #DMA_UNANSWERED} or
     *                {@link #DMA_UNDEFINED}
     */
    void edge(int address, boolean read, boolean write, int value, int dmaByte) {
        int stored = wantsDmaByte() ? readableDmaByte(dmaByte) : 0;
        GameBoyVideoEvent event = output.dmaAddress() == NONE ? processorAccess(address, read, write, value)
                : dmaCopy(stored);
        output = video.step(stored);
        event = event != null ? event : eventOf(output);
        last = event != null ? event : last;
    }

    /** The byte the DMA stores: FF, and a warning, when the one from outside was unreadable. */
    private int readableDmaByte(int dmaByte) {
        if (dmaByte >= 0) {
            return dmaByte;
        }
        warn(dmaByte == DMA_UNANSWERED ? GameBoyVideoProblem.Cause.DMA_UNANSWERED
                : GameBoyVideoProblem.Cause.DMA_UNDEFINED, output.dmaAddress());
        return UNREADABLE;
    }

    /** The processor's access of the cycle that ends, when it was to the video: its event, else null. */
    private GameBoyVideoEvent processorAccess(int address, boolean read, boolean write, int value) {
        if (address == NONE || !GameBoyMap.isVideo(address)) {
            return null;
        }
        if (write) {
            GameBoyVideoWrite result = video.write(address, value);
            if (result == GameBoyVideoWrite.BLOCKED) {
                warn(GameBoyVideoProblem.Cause.BLOCKED_ACCESS, address);
            } else if (result == GameBoyVideoWrite.TURNED_OFF_OUTSIDE_VERTICAL_BLANK) {
                warn(GameBoyVideoProblem.Cause.SCREEN_OFF_OUTSIDE_VERTICAL_BLANK, address);
            }
            return GameBoyVideoEvent.of(result == GameBoyVideoWrite.BLOCKED ? GameBoyVideoEvent.Kind.BLOCKED_WRITE
                    : GameBoyVideoEvent.Kind.WRITE, address, value);
        }
        if (!read) {
            return null;
        }
        if (video.blocks(address)) {
            warn(GameBoyVideoProblem.Cause.BLOCKED_ACCESS, address);
            return GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.BLOCKED_READ, address, video.read(address));
        }
        return GameBoyVideoEvent.of(GameBoyVideoEvent.Kind.READ, address, video.read(address));
    }

    /** The byte the DMA stores at this edge: what came from outside, or the video's own byte when it reads inside. */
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

    /** What the processor reads now at {@code address}, one of the video's: FF when it is blocked. */
    int read(int address) {
        return video.read(address);
    }

    /** What goes on the pins for the cycle that runs now. */
    GameBoyVideoOutput output() {
        return output;
    }

    /** The last thing the video did on its pins. */
    GameBoyVideoEvent last() {
        return last;
    }

    /** A photo of the video itself; taking it shares the VRAM and OAM pages. */
    GameBoyVideoState videoState() {
        return video.state();
    }

    /** The warnings so far, in the order of their causes, in a list of the caller's own. */
    List<GameBoyVideoProblem> problems(String componentId) {
        List<GameBoyVideoProblem> problems = new ArrayList<>();
        for (GameBoyVideoProblem.Cause cause : GameBoyVideoProblem.Cause.values()) {
            Integer address = warnings.get(cause);
            if (address != null) {
                problems.add(GameBoyVideoProblem.of(componentId, cause, address));
            }
        }
        return problems;
    }

    /** Everything needed to go on from an instant, between two edges. */
    record Snapshot(GameBoyVideoState video, GameBoyVideoOutput output, GameBoyVideoEvent last,
                    Map<GameBoyVideoProblem.Cause, Integer> warnings) {
    }

    Snapshot save() {
        return new Snapshot(video.state(), output, last, warnings);
    }

    void restore(Snapshot saved) {
        video.restore(saved.video());
        output = saved.output();
        last = saved.last();
        warnings = saved.warnings();
    }
}
