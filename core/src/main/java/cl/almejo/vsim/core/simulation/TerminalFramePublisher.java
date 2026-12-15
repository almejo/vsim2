package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.standard.TerminalScreenPart;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Terminal window frames of {@link SimulationThread} (spec §9): one {@link TerminalRequest} per Terminal, so the
 * window of one Terminal, the saved output of another and their sounds never take each other's frames. Each request
 * gets its own frame, republished when its screen changes (at most every 16 ms while running, at once while paused),
 * and its own acknowledged bytes. The requests are kept and published on the simulation thread; the frames and the
 * acknowledgements are read and written from any thread. A byte number counts only within its screen and its byte log's
 * epoch: «volver atrás» puts a log back with lower numbers (another epoch), and a number the reader acknowledged in the
 * future it left behind must not hide the bytes of the new one.
 */
final class TerminalFramePublisher {

    private static final long PUBLISH_INTERVAL_NANOS = 16_000_000L;
    /** The owner of no screen: behaviours count from 1. */
    private static final long NO_TERMINAL = 0;

    /** The reader has every byte up to {@code sequence} of the screen {@code owner}, in its byte log {@code epoch}. */
    private record Acknowledgement(long owner, long epoch, long sequence) {
    }

    /** One request and when its frame was last published. Simulation thread only. */
    private static final class Feed {
        private final TerminalRequest request;
        /** The owner of the screen when the request was set: its {@code bytesSince} counts only for that screen. */
        private final long requestOwner;
        /** The epoch of the screen's byte log when the request was set: its {@code bytesSince} counts only there. */
        private final long requestEpoch;
        private boolean requestChanged = true;
        private boolean published;
        private long lastPublishNanos;

        private Feed(TerminalRequest request, long requestOwner, long requestEpoch) {
            this.request = request;
            this.requestOwner = requestOwner;
            this.requestEpoch = requestEpoch;
        }
    }

    private final Map<String, Feed> feeds = new HashMap<>();
    private final Map<String, TerminalWindowFrame> latestFrames = new ConcurrentHashMap<>();
    private final Map<String, Acknowledgement> acknowledgements = new ConcurrentHashMap<>();

    /** Sets (or replaces) the request for its Terminal; on the simulation thread. */
    void set(TerminalRequest request, SimulationEngine engine) {
        Optional<TerminalScreenPart> terminal = engine.terminal(request.componentId());
        feeds.put(request.componentId(), new Feed(request, terminal.map(TerminalScreenPart::owner).orElse(NO_TERMINAL),
                terminal.map(TerminalFramePublisher::epochOf).orElse(NO_TERMINAL)));
    }

    /** Stops the frames of {@code componentId} and forgets the last one; on the simulation thread. */
    void remove(String componentId) {
        feeds.remove(componentId);
        latestFrames.remove(componentId);
        acknowledgements.remove(componentId);
    }

    /** The latest frame of {@code componentId}; empty without a request or when it names no Terminal. Any thread. */
    Optional<TerminalWindowFrame> latest(String componentId) {
        return Optional.ofNullable(latestFrames.get(componentId));
    }

    /**
     * The reader of {@code componentId} has the bytes up to {@code sequence} of screen {@code owner} in its byte log
     * {@code byteEpoch}. Any thread.
     */
    void acknowledge(String componentId, long owner, long byteEpoch, long sequence) {
        acknowledgements.put(componentId, new Acknowledgement(owner, byteEpoch, sequence));
    }

    /** Publishes what changed for every request; on the simulation thread after each tick. */
    void publish(SimulationEngine engine, long nowNanos, boolean running) {
        feeds.forEach((componentId, feed) -> publish(engine, componentId, feed, nowNanos, running));
    }

    /**
     * Publishes a frame when the request changed or the screen did (another screen, another version, more bytes,
     * another glyph from the character ROM).
     * Nothing new, no frame: the history and the bytes are never copied for nothing.
     */
    private void publish(SimulationEngine engine, String componentId, Feed feed, long nowNanos, boolean running) {
        if (running && feed.published && nowNanos - feed.lastPublishNanos < PUBLISH_INTERVAL_NANOS) {
            return;
        }
        Optional<TerminalScreenPart> terminal = engine.terminal(componentId);
        TerminalWindowFrame previous = latestFrames.get(componentId);
        if (!feed.requestChanged && (terminal.isEmpty() && previous == null
                || terminal.isPresent() && previous != null && unchanged(previous, terminal.get()))) {
            return;
        }
        if (terminal.isPresent()) {
            latestFrames.put(componentId, TerminalWindowFrame.capture(terminal.get(), feed.request,
                    bytesSince(componentId, feed, terminal.get()), engine.now()));
        } else {
            latestFrames.remove(componentId);
        }
        feed.requestChanged = false;
        feed.published = true;
        feed.lastPublishNanos = nowNanos;
    }

    /**
     * The frames every request would get now, for an instant of «Play hacia atrás» (see {@link ReversePlayback}): a
     * screen that did not change since {@code previous} keeps its frame (the same object), and no frame carries bytes
     * (a playback sounds nothing and saves nothing new: the saved output only follows the screen back). On the
     * simulation thread.
     */
    Map<String, TerminalWindowFrame> capture(SimulationEngine engine, Map<String, TerminalWindowFrame> previous) {
        Map<String, TerminalWindowFrame> frames = new HashMap<>();
        feeds.forEach((componentId, feed) -> engine.terminal(componentId).ifPresent(terminal ->
                frames.put(componentId, framed(previous.get(componentId), terminal, feed, engine.now()))));
        return frames.equals(previous) ? previous : Map.copyOf(frames);
    }

    private static TerminalWindowFrame framed(TerminalWindowFrame previous, TerminalScreenPart terminal, Feed feed,
                                              long time) {
        return previous != null && unchanged(previous, terminal) ? previous
                : TerminalWindowFrame.capture(terminal, feed.request, terminal.screen().byteLog().lastSequence(), time);
    }

    /** Whether {@code frames} has every Terminal asked for, with what is asked of it now. On the simulation thread. */
    boolean answeredBy(Map<String, TerminalWindowFrame> frames, SimulationEngine engine) {
        return feeds.entrySet().stream().allMatch(asked -> engine.terminal(asked.getKey()).isEmpty()
                || Optional.ofNullable(frames.get(asked.getKey()))
                .filter(frame -> frame.request().equals(asked.getValue().request)).isPresent());
    }

    /** Shows {@code frames} (an instant of «Play hacia atrás») to the requests still set; on the simulation thread. */
    void show(Map<String, TerminalWindowFrame> frames) {
        frames.forEach((componentId, frame) -> {
            if (feeds.containsKey(componentId)) {
                latestFrames.put(componentId, frame);
            }
        });
    }

    private static boolean unchanged(TerminalWindowFrame previous, TerminalScreenPart terminal) {
        return previous.owner() == terminal.owner() && previous.frame().version() == terminal.screen().version()
                && previous.byteEpoch() == epochOf(terminal)
                && previous.lastByteSequence() == terminal.screen().byteLog().lastSequence()
                && previous.glyphs() == terminal.glyphs();
    }

    /**
     * The first byte a frame of {@code terminal} leaves out: the acknowledged ones when the reader acknowledged this
     * screen's current byte log, else the request's when it was set for it, else none (a screen started over, rebuilt
     * or put back by «volver atrás»).
     */
    private long bytesSince(String componentId, Feed feed, TerminalScreenPart terminal) {
        long epoch = epochOf(terminal);
        long asked = feed.requestOwner == terminal.owner() && feed.requestEpoch == epoch
                ? feed.request.bytesSince() : 0;
        Acknowledgement acknowledgement = acknowledgements.get(componentId);
        return acknowledgement != null && acknowledgement.owner() == terminal.owner()
                && acknowledgement.epoch() == epoch ? Math.max(asked, acknowledgement.sequence()) : asked;
    }

    private static long epochOf(TerminalScreenPart terminal) {
        return terminal.screen().byteLog().epoch();
    }
}
