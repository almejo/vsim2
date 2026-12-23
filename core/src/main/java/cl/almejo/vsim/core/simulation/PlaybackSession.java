package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * «Reproducir hacia atrás» of a {@link SimulationThread}: starts a {@link ReversePlayback}, moves it at the speed
 * chosen, publishes the instants it shows and stops it where it is asked, by itself at the oldest saved step, or where
 * it began when something fails. What the thread itself holds (running or not, the last snapshots, the last step)
 * changes through its {@link Host}. Everything runs on the simulation thread, except what says «any thread».
 */
final class PlaybackSession {

    private static final long NANOS_PER_MILLISECOND = 1_000_000L;
    /** The longest wait between two ticks the playback makes up for, like a run forward. */
    private static final double MAXIMUM_MILLISECONDS_PER_TICK = 250.0;
    /** With no instant ready to show, a tick builds the next ones for at most this long. */
    private static final long STARVED_BUILD_NANOS = 10 * NANOS_PER_MILLISECOND;
    /** Otherwise a tick builds the instants before the ones shown for at most this long. */
    private static final long BUILD_NANOS = 6 * NANOS_PER_MILLISECOND;
    /** An instant is published at most this often (about 60 per second: what a frame can show). */
    private static final long PUBLISH_INTERVAL_NANOS = 16 * NANOS_PER_MILLISECOND;
    /**
     * What a window opened meanwhile asks is read of the engine at most this often, until the instants built with it
     * come: each reading re-simulates up to a piece.
     */
    private static final long ASKED_WINDOWS_INTERVAL_NANOS = 100 * NANOS_PER_MILLISECOND;

    private final SimulationEngine engine;
    private final LongSupplier nanoClock;
    private final TerminalFramePublisher terminalFrames;
    private final Host host;

    /** The playback going on; null while there is none. */
    private ReversePlayback playback;
    /** How many playbacks were asked for: the number of the last one. Any thread. */
    private final AtomicLong asked = new AtomicLong();
    /** The number of the playback going on, or of the last one. */
    private long number;
    /**
     * The playback that stopped by itself with nothing asked since: it may still be asked to stop where it was seen.
     */
    private Ended ended;
    private volatile PlaybackInstant latestInstant;
    /** Told on the simulation thread that {@link #latestInstant} is new. */
    private volatile Runnable listener = () -> { };
    private volatile boolean latestPlaying;
    private volatile long oldestReachedSequence;
    /** The playback's moves last published; -1 when its first instant is still to be published. */
    private long movesPublished = -1;
    private long lastPublishNanos;
    /** The «now» of the waveforms last published; -1 when the playback has still to publish them. */
    private long waveformsTimePublished = -1;
    /** The instant shown was built without what some window asks now. */
    private boolean askedWindowsMissing;
    /** True when a window asked since the last time: what it asks is shown in this same tick. */
    private boolean askedWindowsDue;
    private long lastAskedWindowsNanos;
    /** Where the playback began: the nets and the waveforms then (its stop is one step from there). */
    private Map<String, Value> netsAtStart = Map.of();
    private WaveformSnapshot waveformsAtStart = WaveformSnapshot.EMPTY;

    PlaybackSession(SimulationEngine engine, LongSupplier nanoClock, TerminalFramePublisher terminalFrames,
                    Host host) {
        this.engine = engine;
        this.nanoClock = nanoClock;
        this.terminalFrames = terminalFrames;
        this.host = host;
    }

    /** What the playback changes, and reads, of the thread it plays on. */
    interface Host {

        /** Ends the run or the step in progress, as a pause does, and forgets the last step. */
        void stopRunning();

        /** The playback ended with the engine where it stays: {@code wholePlayback} is published as one step back. */
        void settle(StepResult wholePlayback);

        /** Publishes an instant of the playback. */
        void show(SimulationSnapshot snapshot);

        /** Publishes the waveforms of the playback. */
        void showWaveforms(WaveformSnapshot waveforms);

        /** The snapshot published last. */
        SimulationSnapshot lastShown();

        Optional<MemoryMapRequest> memoryMapAsked();

        void showMemoryMap(MemoryMapFrame frame);

        /** Tells the document the live values the engine has now where they differ from {@code before}. */
        void tellLiveValuesChangedFrom(Map<String, Map<String, Object>> before);
    }

    /** A playback that stopped by itself at the oldest saved step, and where it had begun. */
    private record Ended(long number, EngineHistory history, EngineHistory.Place start) {
    }

    /** The number of a playback about to be asked for; any thread. */
    long nextNumber() {
        return asked.incrementAndGet();
    }

    /** The last instant shown ({@link SimulationThread#latestPlaybackInstant()}); any thread. */
    Optional<PlaybackInstant> latestInstant() {
        return Optional.ofNullable(latestInstant);
    }

    /** {@code listener} hears that {@link #latestInstant()} is new; any thread. */
    void setListener(Runnable listener) {
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    /** {@link #playing()} as of the latest published snapshot; any thread. */
    boolean latestPlaying() {
        return latestPlaying;
    }

    /** How many times a playback stopped by itself at the oldest saved step; any thread. */
    long oldestReachedSequence() {
        return oldestReachedSequence;
    }

    boolean playing() {
        return playback != null;
    }

    /** Starts playing backwards from where the engine is, if the history keeps anything before it. */
    void start(long numberAsked) {
        Optional<EngineHistory> history = engine.engineHistory();
        if (playing() || history.isEmpty() || !engine.historySummary().canRewind()) {
            return;
        }
        host.stopRunning();
        number = numberAsked;
        ended = null;
        movesPublished = -1;
        waveformsTimePublished = -1;
        askedWindowsMissing = false;
        askedWindowsDue = false;
        SimulationSnapshot shown = engine.snapshot();
        netsAtStart = shown.netValues();
        waveformsAtStart = engine.waveforms();
        playback = new ReversePlayback(engine, history.get(), shown, this::openWindows,
                PlaybackBuilder.Limits.DEFAULT);
        latestPlaying = true;
    }

    /**
     * Moves the playback back by the time owed for {@code elapsedNanos} at {@code speed} (one instant at an unlimited
     * one) in the tick begun at {@code tickStart}; at the oldest saved step it stops there and says so. The instants
     * before are built ahead, a little in every tick; when there is none to show yet, that comes first, with the whole
     * tick for it.
     */
    void moveBackFor(long elapsedNanos, double speed, long tickStart) {
        if (playback.starved()) {
            playback.buildAhead(timeLeftUntil(tickStart + STARVED_BUILD_NANOS));
        }
        ReversePlayback.Move move = Double.isInfinite(speed)
                ? playback.stepBack()
                : playback.moveBackBy(Math.min(elapsedNanos / (double) NANOS_PER_MILLISECOND,
                        MAXIMUM_MILLISECONDS_PER_TICK) * speed);
        if (move == ReversePlayback.Move.AT_THE_OLDEST) {
            Ended stopped = new Ended(number, engine.engineHistory().orElseThrow(), playback.startPlace());
            stop();
            ended = stopped;
            oldestReachedSequence++;
            return;
        }
        playback.buildAhead(timeLeftUntil(tickStart + BUILD_NANOS));
    }

    private BooleanSupplier timeLeftUntil(long deadline) {
        return () -> nanoClock.getAsLong() < deadline;
    }

    /** The sound of the instants the playback moved back through since the last call, by part. */
    Map<String, int[]> takeSound() {
        return playing() ? playback.takeSound() : Map.of();
    }

    /** Whether the next tick comes at once, instead of leaving the processor alone for a moment. */
    boolean goesOnAtOnce(double speed) {
        return playing() && (Double.isInfinite(speed) || playback.starved());
    }

    /** A request that moves or changes the simulation is about to run: the playback, if any, stops where it is. */
    void stopForARequest() {
        forgetTheEnded();
        if (playing()) {
            stop();
        }
    }

    /** From here on a playback that stopped by itself stays where it stopped. */
    void forgetTheEnded() {
        ended = null;
    }

    /** See {@link SimulationThread#stopPlaybackAt}. */
    void stopAt(long firstAsked, Optional<PlaybackInstant> instant) {
        Optional<StepMark> mark = instant.map(PlaybackInstant::mark);
        Ended stoppedByItself = ended;
        ended = null;
        latestInstant = null;
        if (playing()) {
            stopWhereTheDocumentIs(mark, instant.map(PlaybackInstant::liveValues)
                    .orElse(playback.startLiveValues()));
        } else if (stoppedByItself != null && stoppedByItself.number() >= firstAsked) {
            stoppedByItself.history().goBackTo(mark.orElse(stoppedByItself.start().cursor()),
                    stoppedByItself.start());
            settle();
        } else {
            instant.map(PlaybackInstant::liveValues).ifPresent(host::tellLiveValuesChangedFrom);
        }
    }

    private void stopWhereTheDocumentIs(Optional<StepMark> mark, Map<String, Map<String, Object>> liveValues) {
        try {
            endAt(mark.orElse(playback.startPlace().cursor()));
        } catch (RuntimeException exception) {
            host.tellLiveValuesChangedFrom(liveValues); // the engine is where the playback began, not where it was seen
            throw exception;
        }
    }

    /** Ends the playback at the instant shown, telling the listener it is the last one. */
    private void stop() {
        PlaybackInstant last = new PlaybackInstant(number, playback.shownMark(),
                playback.snapshot().withRunning(false), playback.liveValues(), false);
        endAt(last.mark());
        tell(last);
    }

    private void tell(PlaybackInstant instant) {
        latestInstant = instant;
        listener.run();
    }

    /** The engine goes exactly to {@code mark}, the instant shown or one shown before it (a rewind there). */
    private void endAt(StepMark mark) {
        ReversePlayback stopping = playback;
        playback = null;
        latestPlaying = false;
        stopping.stopAt(mark);
        settle();
    }

    /** The whole playback is one step back, from where it began to where the engine is now. */
    private void settle() {
        host.settle(new StepResult(waveformsAtStart.time(), engine.now(),
                EngineHistory.changedNets(netsAtStart, engine.netValuesById()), engine.nextEventTime()));
    }

    /** Something failed: the playback, if any, ends with the engine back where it began. */
    void abandon() {
        if (!playing()) {
            return;
        }
        ReversePlayback abandoned = playback;
        playback = null;
        latestPlaying = false;
        abandoned.abandon();
        tell(new PlaybackInstant(number, abandoned.startPlace().cursor(), host.lastShown(),
                abandoned.startLiveValues(), false));
    }

    /** Publishes what the playback shows now, and what the windows opened meanwhile ask of it. */
    void publish(long now) {
        publishInstant(now);
        publishWaveforms();
        showAskedWindows(now);
    }

    /**
     * The waveforms as recorded, their «now» at the time reached (what follows it is the dimmed future): it goes back
     * evenly between two instants too, as it goes forward while running.
     */
    private void publishWaveforms() {
        long reached = playback.reachedTime();
        if (reached != waveformsTimePublished) {
            waveformsTimePublished = reached;
            host.showWaveforms(new WaveformSnapshot(waveformsAtStart.version(), reached, waveformsAtStart.headTime(),
                    waveformsAtStart.traces()));
        }
    }

    /** Publishes the instant shown: at most every {@link #PUBLISH_INTERVAL_NANOS}, and only when it moved. */
    private void publishInstant(long now) {
        boolean due = movesPublished < 0 || now - lastPublishNanos >= PUBLISH_INTERVAL_NANOS;
        if (!due || playback.moves() == movesPublished) {
            return;
        }
        SimulationSnapshot shown = playback.snapshot();
        latestInstant = new PlaybackInstant(number, playback.shownMark(), shown, playback.liveValues(), true);
        host.show(shown);
        showWindows(playback.windows());
        askedWindowsMissing = playback.moves() > 0 && !answersTheWindows(playback.windows());
        movesPublished = playback.moves();
        lastPublishNanos = now;
        listener.run();
    }

    /** What the Terminal windows and the memory map show of the engine now, sharing what {@code previous} had. */
    private OpenWindows openWindows(OpenWindows previous) {
        Optional<OpenWindows.MappedMemory> memory = host.memoryMapAsked()
                .flatMap(request -> engine.memory(request.componentId())
                        .map(found -> new OpenWindows.MappedMemory(request.componentId(), found.photoImage())));
        return new OpenWindows(terminalFrames.capture(engine, previous.terminals()), memory);
    }

    /** Shows what the Terminal windows and the memory map asked for, as far as {@code windows} has it. */
    private void showWindows(OpenWindows windows) {
        terminalFrames.show(windows.terminals());
        host.memoryMapAsked().ifPresent(request -> windows.memoryOf(request.componentId())
                .map(image -> MemoryMapFrame.capture(image, request, List.of(), playback.shownTime()))
                .ifPresent(host::showMemoryMap));
    }

    /** Whether {@code windows} has all that the windows ask now (not when one was opened after it was built). */
    private boolean answersTheWindows(OpenWindows windows) {
        return terminalFrames.answeredBy(windows.terminals(), engine) && host.memoryMapAsked()
                .map(MemoryMapRequest::componentId)
                .filter(memory -> engine.memory(memory).isPresent())
                .map(memory -> windows.memoryOf(memory).isPresent())
                .orElse(true);
    }

    /** A window opened while playing backward shows the instant shown too, read of the engine there. */
    private void showAskedWindows(long now) {
        boolean due = askedWindowsDue || now - lastAskedWindowsNanos >= ASKED_WINDOWS_INTERVAL_NANOS;
        if (askedWindowsMissing && due) {
            showWindows(playback.readAtInstantShown(() -> openWindows(OpenWindows.NONE)));
            askedWindowsMissing = false;
            askedWindowsDue = false;
            lastAskedWindowsNanos = now;
        }
    }

    /** Runs {@code ask}, which changes what a window asks; a playback shows it from the instant shown on. */
    void windowAsks(Runnable ask) {
        if (!playing()) {
            ask.run();
            return;
        }
        playback.readAtInstantShown(() -> {
            ask.run();
            return Optional.empty();
        });
        askedWindowsMissing = true;
        askedWindowsDue = true;
    }

    /** What {@code reading} answers of the engine; during a playback, of the instant shown. */
    <T> T read(Supplier<T> reading) {
        return playing() ? playback.readAtInstantShown(reading) : reading.get();
    }

    /** The instant shown by the playback going on. */
    SimulationSnapshot shown() {
        return playback.snapshot();
    }

    /** {@code atStart}, the history as it was when the playback going on began, with the instant shown in it. */
    HistorySummary historyAtInstantShown(HistorySummary atStart) {
        return atStart.withCursor(playback.shownMark().position());
    }

    /** For measurements: rough bytes held now; 0 while it does not play. */
    long estimatedBytes() {
        return playing() ? playback.estimatedBytes() : 0;
    }
}
