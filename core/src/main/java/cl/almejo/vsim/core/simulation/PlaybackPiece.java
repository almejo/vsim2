package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.terminal.TerminalFrame;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A few thousand events of the history as «Play hacia atrás» shows them: one {@link Frame} at the end of every time
 * with events, oldest first. A frame is not an engine state, only what the window shows (net values, visible states,
 * problems, Terminal frames, the mapped memory), and only as the difference from the frame before it: the newest one is
 * kept whole and each frame keeps what the previous one had where they differ, so the frames are walked from the newest
 * back. The piece keeps the engine state it was re-simulated from, so the playback stops anywhere in it in little time.
 * Immutable once built; built and read on the simulation thread.
 */
final class PlaybackPiece {

    /** Rough bytes of a net's value kept (its index, its reference and the value itself, often a shared one). */
    private static final long VALUE_BYTES = 48;
    /** Rough bytes of a frame without what changed (the record, its mark and the difference's empty arrays). */
    private static final long FRAME_BYTES = 200;
    /** Rough bytes of a visible state of a part with a few values. */
    private static final long STATE_BYTES = 64;
    /** Rough bytes of one element of a long visible state (a sample, a word, a cell's reference). */
    private static final long ELEMENT_BYTES = 8;
    /** Rough bytes of a sound chip's visible state: its registers, channel counters and the four scopes. */
    private static final long SOUND_STATE_BYTES = 2_000;
    /** Rough bytes of a word of a memory's content window (its reference and the boxed number). */
    private static final long WINDOW_WORD_BYTES = 24;

    /**
     * One instant: where it is in the history, what the instant before it had where they differ, its problems, the
     * parts' live values and what the other windows show (these three shared with the instant before while they stay
     * the same), and the sound the parts made on the way from the instant before to this one (frames of a sound chip,
     * played from the last to the first when the playback goes back through it).
     */
    record Frame(StepMark mark, ShownValues.Difference before, List<Problem> problems,
                 Map<String, Map<String, Object>> liveValues, OpenWindows windows, Map<String, int[]> sound) {

        long time() {
            return mark.position().time();
        }
    }

    private final EngineHistory.Checkpoint from;
    private final List<Frame> frames;
    private final Value[] newestValues;
    private final VisibleState[] newestStates;
    private final long estimatedBytes;

    private PlaybackPiece(EngineHistory.Checkpoint from, List<Frame> frames, ShownValues newest, long framesBytes) {
        this.from = from;
        this.frames = List.copyOf(frames);
        this.newestValues = newest.values();
        this.newestStates = newest.states();
        this.estimatedBytes = framesBytes + from.estimatedBytes()
                + (long) (newestValues.length + newestStates.length) * Long.BYTES;
    }

    /** The engine state at or before every instant of the piece, to go to any of them. */
    EngineHistory.Checkpoint from() {
        return from;
    }

    int size() {
        return frames.size();
    }

    Frame frame(int index) {
        return frames.get(index);
    }

    /** The value net {@code index} has at the newest instant. */
    Value newestValue(int index) {
        return newestValues[index];
    }

    /** The visible state part {@code index} has at the newest instant. */
    VisibleState newestState(int index) {
        return newestStates[index];
    }

    /** Rough bytes the piece holds, the engine state it starts from counted whole. */
    long estimatedBytes() {
        return estimatedBytes;
    }

    /** Collects the instants of a piece as a re-simulation passes them, oldest first. */
    static final class Gatherer {
        private final ShownValues shown;
        private final List<Frame> frames = new ArrayList<>();
        private OpenWindows windows = OpenWindows.NONE;
        private long bytes;

        Gatherer(ShownValues shown) {
            this.shown = Objects.requireNonNull(shown, "shown");
        }

        /** What the windows show at the instant added last, to share what did not change. */
        OpenWindows previousWindows() {
            return windows;
        }

        boolean isEmpty() {
            return frames.isEmpty();
        }

        /** Rough bytes of the frames gathered so far. */
        long bytes() {
            return bytes;
        }

        /** The engine stands at {@code mark}, with {@code windowsNow} in the other windows. */
        void add(StepMark mark, OpenWindows windowsNow) {
            ShownValues.Difference before = shown.read();
            Map<String, int[]> sound = shown.takeSound();
            frames.add(new Frame(mark, before, shown.problems(), shown.liveValues(mark.inputSequence()), windowsNow,
                    sound));
            bytes += FRAME_BYTES + VALUE_BYTES * before.nets().length + soundBytes(sound);
            for (int index = 0; index < before.parts().length; index++) {
                bytes += bytesNotShared(before.statesBefore()[index], shown.state(before.parts()[index]));
            }
            bytes += bytesNotShared(windowsNow);
            windows = windowsNow;
        }

        /** The sound frames a piece keeps count in its bytes, so a stretch with much sound splits like any other. */
        private static long soundBytes(Map<String, int[]> sound) {
            long total = 0;
            for (int[] frames : sound.values()) {
                total += (long) frames.length * Integer.BYTES;
            }
            return total;
        }

        private long bytesNotShared(OpenWindows windowsNow) {
            long added = 0;
            for (Map.Entry<String, TerminalWindowFrame> entry : windowsNow.terminals().entrySet()) {
                if (windows.terminals().get(entry.getKey()) != entry.getValue()) {
                    added += bytesOf(entry.getValue());
                }
            }
            if (windowsNow.memory().isPresent() && windows.memory().isPresent()) {
                added += windowsNow.memory().get().image()
                        .estimatedBytesNotSharedWith(windows.memory().get().image());
            }
            return added;
        }

        PlaybackPiece build(EngineHistory.Checkpoint from) {
            return new PlaybackPiece(from, frames, shown, bytes + newestImageBytes());
        }

        /** The images of the pixel screens at the newest instant, which the others are counted against. */
        private long newestImageBytes() {
            long images = 0;
            for (VisibleState state : shown.states()) {
                images += state instanceof VisibleState.PixelScreenState screen ? screen.image().estimatedBytes() : 0;
            }
            return images;
        }

        /** What keeping {@code before} adds while {@code now}, the state that came after it, is kept too. */
        private static long bytesNotShared(VisibleState before, VisibleState now) {
            if (before instanceof VisibleState.PixelScreenState screen
                    && now instanceof VisibleState.PixelScreenState next) {
                return STATE_BYTES + screen.image().estimatedBytesNotSharedWith(next.image());
            }
            return bytesOf(before);
        }

        private static long bytesOf(VisibleState state) {
            return STATE_BYTES + switch (state) {
                case VisibleState.TimeDiagramState diagram -> diagram.samples().size() * ELEMENT_BYTES;
                case VisibleState.MemoryState memory -> memory.window().size() * WINDOW_WORD_BYTES;
                case VisibleState.LedMatrixState matrix -> matrix.rows().size() * VALUE_BYTES;
                case VisibleState.GameBoySoundState chip -> SOUND_STATE_BYTES;
                case VisibleState.DmgCpuState chip -> SOUND_STATE_BYTES;
                case VisibleState.TerminalState terminal -> cellBytes(terminal.frame());
                case VisibleState.UartState uart -> uart.screen().map(screen -> cellBytes(screen.frame())).orElse(0L);
                default -> 0;
            };
        }

        /** The rows that scrolled off are shared with the screen: only their references count. */
        private static long bytesOf(TerminalWindowFrame frame) {
            return STATE_BYTES + cellBytes(frame.frame())
                    + frame.historyLines() * ELEMENT_BYTES + frame.transcript().length();
        }

        private static long cellBytes(TerminalFrame screen) {
            return (long) screen.rows() * screen.columns() * ELEMENT_BYTES;
        }
    }
}
