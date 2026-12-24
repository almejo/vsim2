package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.standard.MemoryBehavior;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.terminal.TypingEdit;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Runs a {@link SimulationEngine} on its own thread. Every request is queued and applied there;
 * other threads only read the immutable {@link #latestSnapshot()}.
 */
public final class SimulationThread implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger(SimulationThread.class);
    private static final long NANOS_PER_MILLISECOND = 1_000_000L;
    private static final double MAXIMUM_MILLISECONDS_PER_TICK = 250.0;
    private static final long PARK_NANOS = 2 * NANOS_PER_MILLISECOND;
    /** Waveform snapshots are republished at most this often (about 60 per second). */
    private static final long WAVEFORM_PUBLISH_INTERVAL_NANOS = 16 * NANOS_PER_MILLISECOND;
    /** Memory map frames are republished at most this often, like the waveforms. */
    private static final long MEMORY_MAP_PUBLISH_INTERVAL_NANOS = 16 * NANOS_PER_MILLISECOND;
    /** A running tick advances the engine for at most this long of real time, then publishes and serves requests. */
    private static final long TICK_BUDGET_NANOS = 10 * NANOS_PER_MILLISECOND;
    /** While running, the snapshot is rebuilt at most this often (about 60 per second: what a frame can show). */
    private static final long SNAPSHOT_INTERVAL_NANOS = 16 * NANOS_PER_MILLISECOND;
    /** Nor more often than this many times its own cost, so a huge circuit's snapshot takes at most a fifth. */
    private static final long SNAPSHOT_COST_SHARE = 5;
    /** The achieved speed is averaged over windows this long. */
    private static final long SPEED_WINDOW_NANOS = 250 * NANOS_PER_MILLISECOND;
    /** The engine runs in slices that aim at this long of real time each, so a tick can stop near its budget. */
    private static final long SLICE_TARGET_NANOS = 2 * NANOS_PER_MILLISECOND;
    /** The units of a slice before the engine's pace is known, and after a request (the circuit may have changed). */
    private static final long INITIAL_SLICE_UNITS = 1_000;
    /** A slice never asks for more than this, however idle the circuit, so the simulated time stays sane. */
    private static final long MAXIMUM_SLICE_UNITS = 1_000_000_000L;

    private final SimulationEngine engine;
    private final LongSupplier nanoClock;
    private final long closeTimeoutMillis;
    private final RequestQueue requests = new RequestQueue();
    /** The receipts of the budgeted requests not answered yet: failed with {@link ClosedException} on close. */
    private final Set<CompletableFuture<RequestReport>> waitingReports = ConcurrentHashMap.newKeySet();
    /** The {@link #requestMemoryContents} answers not given yet: completed empty on close. */
    private final Set<CompletableFuture<Optional<MemoryContents>>> waitingContents = ConcurrentHashMap.newKeySet();
    /** The {@link #typeBytes} and {@link #typeCharacters} answers not given yet: completed with 0 on close. */
    private final Set<CompletableFuture<Integer>> waitingTyping = ConcurrentHashMap.newKeySet();
    /** The {@link #requestTerminalReading} answers not given yet: completed empty on close. */
    private final Set<CompletableFuture<Optional<TerminalReading>>> waitingReadings = ConcurrentHashMap.newKeySet();
    /** The {@link #requestTypingQueueSize} answers not given yet: completed empty on close. */
    private final Set<CompletableFuture<OptionalInt>> waitingQueueSizes = ConcurrentHashMap.newKeySet();
    /** The {@link #requestHistorySummary} answers not given yet: completed with the last summary on close. */
    private final Set<CompletableFuture<HistorySummary>> waitingSummaries = ConcurrentHashMap.newKeySet();
    private volatile SimulationSnapshot latestSnapshot = SimulationSnapshot.EMPTY;
    private volatile WaveformSnapshot latestWaveforms = WaveformSnapshot.EMPTY;
    /** The last memory map frame for the current request; null without a request or a memory to answer it. */
    private volatile MemoryMapFrame latestMemoryMap;
    /** The Terminal window frames: one request and one frame per Terminal. */
    private final TerminalFramePublisher terminalFrames = new TerminalFramePublisher();
    /** The last «Avanzar» or paused interaction (M6.1-B) since the simulation last ran; null when there is none. */
    private volatile StepReport latestStep;
    /** The engine's next event time, refreshed with every published snapshot (M6.1-B). */
    private volatile OptionalLong latestNextEventTime = OptionalLong.empty();

    /** The last pause a part asked for ({@link #latestPauseNotice()}); null before the first and after a restart. */
    private volatile PauseNotice latestPauseNotice;

    /** What the history of «volver atrás» keeps and where the engine is in it, after every request and tick. */
    private volatile HistorySummary latestHistory;
    /** The last thing that happened to the history worth saying ({@link #latestHistoryNotice()}); null before. */
    private volatile HistoryNotice latestHistoryNotice;
    private long historyNoticeSequence;
    /** Told on this thread the live values a rewind gave back ({@link #setRewoundLiveValuesListener}). */
    private volatile Consumer<Map<String, Map<String, Object>>> rewoundLiveValuesListener = values -> { };
    /** Hears the sound chips' frames, by part, as the simulation makes them ({@link #setSoundListener}). */
    private volatile Consumer<Map<String, int[]>> soundListener = frames -> { };
    /** The tick being run moved the simulation forward by itself (a run), so what the sound chips made is heard. */
    private boolean runThisTick;
    /** The units the run of this tick advanced. */
    private long unitsThisTick;
    /** «Sonido continuo»: the steady speed the simulation aims at instead of the chosen one, while on. */
    private final SteadySpeed steadySpeed = new SteadySpeed();
    private volatile OptionalDouble steadySoundShare = OptionalDouble.empty();
    private volatile DoubleConsumer steadySoundListener = share -> { };
    private volatile boolean soundReserveShort;

    /** The engine's pending components while paused, empty while running (M6.1-B), written with the next event time. */
    private volatile Set<String> latestPendingComponents = Set.of();
    /** «Reproducir hacia atrás»: the playback going on, if any, and what it showed. */
    private final PlaybackSession playback;
    /** «Hasta que cambie un cable»: the search for a net's change going on, if any, and how the last one ended. */
    private final NetChangeSearch search;
    private volatile NetChangeReport latestNetChange;
    private volatile NetChangeProgress netChangeProgress;
    private volatile boolean stopRequested;
    private Thread thread;

    // Only touched on the simulation thread (or by tick() in tests).
    private boolean running;
    /** Nothing moves by itself while true ({@link #setHeld}); whether it runs is {@link #running}'s alone to say. */
    private boolean held;
    private volatile double speed = SimulationSpeeds.DEFAULT;
    private double pendingUnits;
    private long sliceUnits = INITIAL_SLICE_UNITS;
    /** True when a request, a pause or a failure must publish at once, whatever the snapshot cadence. */
    private boolean snapshotDue = true;
    private long lastSnapshotNanos;
    /** How long the last rebuild of the snapshot took. */
    private long snapshotCostNanos;
    /** True when the last tick used up its budget: the engine is behind the speed asked for. */
    private boolean saturated;
    /** The engine's {@link SimulationEngine#eventsRun()} when the snapshot was last rebuilt. */
    private long eventsAtSnapshot;
    private long speedWindowStartNanos;
    private long speedWindowUnits;
    private volatile double achievedUnitsPerMillisecond;
    private boolean firstTick = true;
    private long lastTickNanos;
    private String failure;
    private boolean pauseOnShortCircuit;
    private Set<String> shortCircuitNets = Set.of();
    /** True when the engine or the run state changed since the last published snapshot. */
    private boolean snapshotStale = true;
    private boolean waveformsPublished;
    private long lastWaveformPublishNanos;
    /** What the memory map asks for; null when it asks for nothing. */
    private MemoryMapRequest memoryMapRequest;
    /** True when something ran since the last memory map frame (a request, a running tick). */
    private boolean memoryMapStale;
    private boolean memoryMapPublished;
    private long lastMemoryMapPublishNanos;
    private long stepSequence;
    /** The «Avanzar N t» still running in slices (SIM-3); null when none. */
    private StepInProgress stepInProgress;
    /** The live values of the parts when the search backward going on began; empty while there is none. */
    private Optional<Map<String, Map<String, Object>>> liveValuesBeforeSearch = Optional.empty();
    /** When the current tick's real-time budget ends: a step in progress runs its slices until then. */
    private long tickDeadline;
    /** The {@link #published()} futures whose request ran in this tick, completed once it has published. */
    private final List<CompletableFuture<SimulationSnapshot>> publicationWaiters = new ArrayList<>();

    public SimulationThread(SimulationEngine engine) {
        this(engine, System::nanoTime);
    }

    SimulationThread(SimulationEngine engine, LongSupplier nanoClock) {
        this(engine, nanoClock, TimeUnit.SECONDS.toMillis(2));
    }

    SimulationThread(SimulationEngine engine, LongSupplier nanoClock, long closeTimeoutMillis) {
        this.engine = engine;
        this.nanoClock = nanoClock;
        this.closeTimeoutMillis = closeTimeoutMillis;
        this.playback = new PlaybackSession(engine, nanoClock, terminalFrames, new PlaybackHost());
        this.search = new NetChangeSearch(engine);
        this.latestHistory = engine.historySummary(); // the thread does not run yet: nothing else touches the engine
    }

    public synchronized void start() {
        if (thread != null) {
            return;
        }
        thread = new Thread(this::loop, "vsim-simulation");
        thread.setDaemon(true);
        thread.start();
    }

    public void update(FlatCircuit circuit) {
        requests.add(() -> {
            engine.update(circuit);
            failure = null;
        });
    }

    /**
     * Replaces the circuit and binds the waveform channels (as {@link #setProbes}) in one request, so no tick runs
     * between them (spec §3.4). The channels are bound even when the circuit is rejected.
     */
    public void update(FlatCircuit circuit, Map<String, String> channels) {
        Map<String, String> copy = Map.copyOf(channels);
        requests.add(() -> {
            engine.update(circuit, copy);
            failure = null;
        });
    }

    /**
     * «Reiniciar» (M6.1-B): the simulation of {@code circuit} starts again at time 0 with the switches where they are
     * ({@link SimulationEngine#restart}); running or paused stays as it was, a failure is cleared.
     */
    public void restart(FlatCircuit circuit, Map<String, String> channels) {
        Map<String, String> copy = Map.copyOf(channels);
        requests.add(() -> restartNow(circuit, copy));
    }

    /** On the simulation thread: restarts the engine and forgets the old timeline's step, notice and failure. */
    private void restartNow(FlatCircuit circuit, Map<String, String> channels) {
        stepInProgress = null;
        engine.restart(circuit, channels);
        latestNetChange = null;
        latestStep = null; // the old timeline's last jump must not come back as «(+N)»
        latestPauseNotice = null;
        failure = null;
        pendingUnits = 0;
    }

    /**
     * The circuit could not be prepared ({@code cause}): pauses and publishes the failure, keeping the last circuit
     * until the next {@link #update}.
     */
    public void reportFailure(Throwable cause) {
        requests.add(() -> publishFailure(cause));
    }

    /**
     * Push button {@code componentId} is pressed: it drives 1 from now on. Like a click, while paused it publishes a
     * {@link #latestStep()} with the nets that changed. A component that is gone or is not an input is skipped.
     */
    public void pressButton(String componentId) {
        driveButton(componentId, Value.ONE);
    }

    /** Push button {@code componentId} is released: it drives 0 again (see {@link #pressButton}). */
    public void releaseButton(String componentId) {
        driveButton(componentId, Value.ZERO);
    }

    /**
     * Game pad {@code componentId} holds exactly the buttons of {@code held} (8 bits, bit 0 = right … bit 7 = start;
     * zero lets everything go). Like {@link #pressButton}, while paused it publishes a {@link #latestStep()}.
     */
    public void holdButtons(String componentId, Value held) {
        driveButton(componentId, held);
    }

    private void driveButton(String componentId, Value value) {
        requests.add(new ServedMeanwhile(() -> driveNow(componentId, value)));
    }

    /** On the simulation thread: drives the button; while paused the change is a published step. */
    private void driveNow(String componentId, Value value) {
        skippingAGoneInput(componentId, () -> applyNow(new SimulationInput.SetInput(componentId, value)));
    }

    /**
     * On the simulation thread: applies {@code input}; while paused the change is a published step (not when it
     * changed nothing).
     */
    private void applyNow(SimulationInput input) {
        if (running) {
            engine.apply(input);
        } else {
            InputResult.Tracked tracked = engine.applyTracked(input);
            if (tracked.result().changed()) {
                publishStep(tracked.step());
            }
        }
    }

    /**
     * Runs {@code setting}, which sets the input {@code componentId}; one that is gone or is not an input is skipped
     * (the circuit may have changed since the request was queued).
     */
    private static void skippingAGoneInput(String componentId, Runnable setting) {
        try {
            setting.run();
        } catch (IllegalArgumentException exception) {
            LOGGER.debug("Input {} not set: {}", componentId, exception.getMessage());
        }
    }

    /**
     * Bytes typed into component {@code componentId} (a Teclado; one key's character or sequence), queued like a click:
     * while paused it also publishes a {@link #latestStep()}, so the view shows it as a step. Completes on the
     * simulation thread with how many bytes the part took (0 when it is gone, does not take typing or is full), and
     * with 0 at once when the thread is closed. Never wait for it on the EDT.
     */
    public CompletableFuture<Integer> typeBytes(String componentId, byte[] bytes) {
        byte[] copy = bytes.clone();
        return typing(new SimulationInput.TypeBytes(componentId, copy));
    }

    /**
     * Typed characters (each one's bytes; a paste) into component {@code componentId}, in order, stopping at the first
     * one it does not take whole ({@link SimulationEngine#typeCharacters}); as {@link #typeBytes}, but completing with
     * how many characters it took.
     */
    public CompletableFuture<Integer> typeCharacters(String componentId, List<byte[]> characters) {
        List<byte[]> copy = characters.stream().map(byte[]::clone).toList();
        return typing(new SimulationInput.TypeCharacters(componentId, copy));
    }

    /** An edit of the not-yet-read typed text of {@code componentId}; while paused it is a step, as a click. */
    public void editTyping(String componentId, TypingEdit edit) {
        requests.add(new ServedMeanwhile(() -> applyNow(new SimulationInput.EditTyping(componentId, edit))));
    }

    /** Queues {@code typing} with the {@link #driveButton} template, answering what it took. */
    private CompletableFuture<Integer> typing(SimulationInput typing) {
        CompletableFuture<Integer> future = new CompletableFuture<>();
        if (stopRequested) {
            future.complete(0);
            return future;
        }
        waitingTyping.add(future);
        future.whenComplete((taken, failure) -> waitingTyping.remove(future));
        requests.add(new ServedMeanwhile(() -> typeNow(future, typing)));
        if (stopRequested) {
            future.complete(0);
        }
        return future;
    }

    /** On the simulation thread: runs the typing, completing {@code future} with what it took (0 if it throws). */
    private void typeNow(CompletableFuture<Integer> future, SimulationInput typing) {
        try {
            if (running) {
                future.complete(engine.apply(typing).taken());
            } else {
                InputResult.Tracked typed = engine.applyTracked(typing);
                publishStep(typed.step());
                future.complete(typed.result().taken());
            }
        } catch (RuntimeException exception) {
            future.complete(0);
            throw exception;
        }
    }

    /** Clicks a component. While paused it also publishes a {@link #latestStep()} with the nets that changed. */
    public void interact(String componentId) {
        requests.add(new ServedMeanwhile(() -> applyNow(new SimulationInput.Interact(componentId))));
    }

    /**
     * New live values for running components ({@link SimulationEngine#takeLiveValues}: a Switch's «Valor» changed by a
     * click, its undo or redo), without a new circuit or token. While paused, one that changes something publishes a
     * step like a click, so the view shows an undone click too.
     */
    public void takeLiveValues(Map<String, Map<String, Object>> parametersById) {
        Map<String, Map<String, Object>> copy = Map.copyOf(parametersById);
        requests.add(new ServedMeanwhile(() -> applyNow(new SimulationInput.TakeLiveValues(copy))));
    }

    /** Clicks bit {@code bit} of a multi-bit switch; like {@link #interact}, a paused click publishes a step. */
    public void interactBit(String componentId, int bit) {
        requests.add(new ServedMeanwhile(() -> applyNow(new SimulationInput.InteractBit(componentId, bit))));
    }

    /**
     * «Avanzar» (M6.1-B): runs every event of the next simulation time and publishes the result as
     * {@link #latestStep()}. Ignored while running. A zero-delay loop fails like any engine error: paused, with the
     * failure in the snapshot.
     */
    public void advanceToNextEvent() {
        requests.add(() -> advanceNow(engine::advanceToNextEvent));
    }

    /** On the simulation thread: when paused, finishes the step in progress and publishes what {@code advance} did. */
    private void advanceNow(Supplier<StepResult> advance) {
        if (!running) {
            finishStep();
            publishStep(advance.get());
        }
    }

    /**
     * «Avanzar al próximo flanco de reloj» ({@link ClockEdgeMode#ANY}) and «Avanzar un ciclo de reloj»
     * ({@link ClockEdgeMode#FALLING}): see {@link SimulationEngine#advanceToNextClockEdge(ClockEdgeMode)}; published
     * as {@link #latestStep()} like «Avanzar». Ignored while running; failures pause like any engine error.
     */
    public void advanceToNextClockEdge(ClockEdgeMode mode) {
        Objects.requireNonNull(mode, "mode");
        requests.add(() -> advanceNow(() -> engine.advanceToNextClockEdge(mode)));
    }

    /**
     * Switches the history of «volver atrás» on or off, with its memory limit and photo interval (spec
     * 2026-12-14-volver-atras-design §1, §4.7; see {@link SimulationEngine#setHistoryEnabled} and
     * {@link SimulationEngine#setEventsPerPhoto}); queued like every request. Switching it off clears it, said by
     * {@link #latestHistoryNotice()} when it kept something; new limits keep what it holds.
     */
    public void setHistory(boolean enabled, HistoryLimits limits) {
        Objects.requireNonNull(limits, "limits");
        requests.add(() -> {
            engine.setEventsPerPhoto(limits.eventsPerPhoto());
            engine.setHistoryEnabled(enabled, limits.bytes());
        });
    }

    /** What the history keeps and where the engine is in it, refreshed after every request and every tick. */
    public HistorySummary latestHistory() {
        return latestHistory;
    }

    /**
     * The last time the history was cleared or its future discarded, when it lost something (once per event: a newer
     * one has a greater {@link HistoryNotice#sequence()}); empty before the first.
     */
    public Optional<HistoryNotice> latestHistoryNotice() {
        return Optional.ofNullable(latestHistoryNotice);
    }

    /**
     * {@code listener} hears, on the simulation thread, the raw parameters of the parts whose live values a rewind or
     * {@link #goToTime} gave back (a Switch's «Valor» from before a click), or an input repeated going forward after
     * one, so the document can follow them; only when some changed. Replaces the listener set before.
     */
    public void setRewoundLiveValuesListener(Consumer<Map<String, Map<String, Object>>> listener) {
        rewoundLiveValuesListener = Objects.requireNonNull(listener, "listener");
    }

    /**
     * {@code listener} hears, on the simulation thread and so without ever waiting, the sound frames the sound chips
     * made in each tick (by part id, packed as {@code GameBoySoundFrame} says): going forward while the simulation
     * runs, and in reverse order while «Play hacia atrás» goes back through them. A step, a rewind, a jump and a
     * search are silent. Replaces the listener set before.
     */
    public void setSoundListener(Consumer<Map<String, int[]>> listener) {
        soundListener = Objects.requireNonNull(listener, "listener");
    }

    /**
     * «Sonido continuo»: while {@code steady}, the simulation runs at an even share of the real speed of its sound
     * chips, one this machine holds, which it finds by itself; the speed of {@link #setSpeed} is kept aside and holds
     * again when this is turned off. Until a chip makes sound the chosen speed goes on; then one second at full speed
     * finds the share.
     */
    public void setSteadySound(boolean steady) {
        requests.add(new HarmlessToPlayback(() -> {
            steadySpeed.turn(steady);
            steadySoundShare = steadySpeed.share();
        }));
    }

    /**
     * The sound's reserve is running short: the share goes down if this machine has no room left at it. Any thread, as
     * often as it likes: the calls of the same second count once.
     */
    public void soundReserveShort() {
        soundReserveShort = true;
    }

    /**
     * The share of the real speed aimed at now (0.75); empty while «Sonido continuo» is off or looking for it, also
     * again when a chip's clock stopped or changed.
     */
    public OptionalDouble steadySoundShare() {
        return steadySoundShare;
    }

    /**
     * {@code listener} is told each new share on the simulation thread, after the last sound made at the one before
     * and before the first made at the new one. Replaces the listener set before.
     */
    public void setSteadySoundListener(DoubleConsumer listener) {
        steadySoundListener = Objects.requireNonNull(listener, "listener");
    }

    /**
     * «Retroceder» ({@link SimulationEngine#rewind}): ignored while running, like the steps forward; a «Avanzar N t»
     * in progress is dropped, and the rewind is published as a {@link #latestStep()} that goes back in time, with the
     * nets whose value differs between the two positions. Nothing happens with the history off or at its oldest step.
     */
    public void rewind(RewindKind kind) {
        Objects.requireNonNull(kind, "kind");
        requests.addOrJoin(new QueuedRewind(kind, this::rewindNow), last -> QueuedRewind.joined(last, kind));
    }

    /**
     * Goes to {@code time} in the saved history, backward or forward ({@link SimulationEngine#goToTime}), for a drag of
     * the waveforms: ignored while running, as {@link #rewind}; a playback stops first. Asked again before it is
     * served, with nothing else asked in between, only the newest time counts; one is served per tick and published in
     * it. No step is published and {@link #latestStep()} becomes empty; the live values it gives back are told as after
     * a rewind. Nothing happens with the history off. Any thread.
     */
    public void goToTime(long time) {
        requests.addOrJoin(new QueuedTravel(time, this::goToTimeNow), last -> QueuedTravel.replaced(last, time));
    }

    /** The drag ended: the states kept to go quickly from one time to another are forgotten. Any thread. */
    public void releaseKeptStates() {
        requests.add(new HarmlessToPlayback(engine::releaseKeptStates));
    }

    /**
     * «Reproducir hacia atrás» ({@link ReversePlayback}): the saved history is shown from the instant the engine is at
     * back to its oldest step, at the speed of {@link #setSpeed} (at an unlimited one, one instant per tick), the
     * snapshots, the waveforms' «now», the Terminal frames and the memory map going back like a film. A
     * running simulation or a «Avanzar N t» in progress stops first. It stops by itself at the oldest saved step
     * ({@link #oldestReachedSequence()}). A request that moves or changes the simulation stops it first, the engine
     * then put exactly at the instant shown (a normal rewind), so «Pausar» leaves it there and an input from there
     * discards the future. The ones that only read (the receipts of {@link #report()}, the memories, the Terminals,
     * what the windows ask) are answered with the instant shown and leave it playing, as do {@link #setSpeed} and
     * {@link #setPauseOnShortCircuit}; the AI's steps are refused as while running. Nothing happens with the history
     * off or when it keeps nothing earlier.
     *
     * @return the number of this playback, greater than every one asked before ({@link PlaybackInstant#playback()})
     */
    public long playBackward() {
        long number = playback.nextNumber();
        requests.add(new HarmlessToPlayback(() -> {
            stopSearch();
            playback.start(number);
        }));
        return number;
    }

    /**
     * The last instant a playback backwards showed, written before its snapshot: while it plays, and after it stopped
     * by itself; empty before the first and once a request stopped it.
     */
    public Optional<PlaybackInstant> latestPlaybackInstant() {
        return playback.latestInstant();
    }

    /**
     * {@code listener} hears, on the simulation thread, that {@link #latestPlaybackInstant()} is a new one, so the
     * document follows the film. Replaces the listener set before.
     */
    public void setPlaybackListener(Runnable listener) {
        playback.setListener(listener);
    }

    /**
     * Stops the playback numbered {@code firstAsked} or later exactly at {@code instant}, one it showed, or where it
     * began when empty; also when it stopped by itself meanwhile: the engine goes back to that instant. The request
     * queued next finds the simulation paused there. The listener is not told: who asks knows the live values of that
     * instant.
     */
    public void stopPlaybackAt(long firstAsked, Optional<PlaybackInstant> instant) {
        requests.add(new HarmlessToPlayback(() -> {
            stopSearch();
            playback.stopAt(firstAsked, instant);
        }));
    }

    /** Whether «Reproducir hacia atrás» is playing, as of the latest published snapshot (written before it). */
    public boolean playingBackward() {
        return playback.latestPlaying();
    }

    /** How many times a playback backwards stopped by itself at the oldest saved step (the status bar says it once). */
    public long oldestReachedSequence() {
        return playback.oldestReachedSequence();
    }

    /**
     * «Avanzar hasta que cambie» and «Retroceder hasta que cambie» (spec 2026-12-16-hasta-que-cambie-un-cable-design):
     * the simulation goes right after the next, or the previous, change of a net ({@link NetChangeSearch}), or of the
     * instruction count of a CPU part ({@link InstructionRequest}, its buttons ▶| |◀). Ignored while another search
     * goes on, for something that is not in the circuit and, backward, with the history off; a wire search is also
     * ignored while running, an instruction search first ends the run, as «Pausar» does. The same one asked again
     * before it starts is one request. A playback backwards or a «Avanzar N t» in progress stops first. It is done in
     * slices within each tick's real-time budget, the snapshots saying it as running and {@link #netChangeProgress()}
     * how far it is; {@link #latestNetChange()} says how it ended, and {@link #latestStep()} what it did when the
     * simulation moved.
     * <p>Meanwhile the requests that only read are served. An input is applied too while looking forward, and the
     * search goes on from there. Any other request ends it first, as {@link #stopNetChangeSearch} does, and so does
     * an input while looking backward. A backward search shows nothing of the past it looks at: what is published, and
     * what is read meanwhile, is where the simulation stands. «Reiniciar» forgets it; a failure or one of the engine's
     * limits ends it without a report, being told by themselves. Any thread.
     */
    public void searchNetChange(ChangeRequest request) {
        requests.addOrJoin(new QueuedNetChangeSearch(request, this::searchNetChangeNow),
                last -> QueuedNetChangeSearch.joined(last, request));
    }

    /**
     * Stops the search {@code request} asked for, if it goes on or still waits: forward the simulation stays where it
     * got, backward it is where it began. It must be the same object that was asked for: an equal one may be another
     * window's, whose search goes on. Any thread.
     */
    public void stopNetChangeSearch(ChangeRequest request) {
        requests.add(new HarmlessToPlayback(() -> stopSearchOf(request)));
    }

    /**
     * How the last search for a net's change ended (the AI's too), written before the snapshot that shows it; empty
     * before the first and after a «Reiniciar».
     */
    public Optional<NetChangeReport> latestNetChange() {
        return Optional.ofNullable(latestNetChange);
    }

    /** The search for a net's change that goes on and the time it has got to; empty while there is none. */
    public Optional<NetChangeProgress> netChangeProgress() {
        return Optional.ofNullable(netChangeProgress);
    }

    /** On the simulation thread: starts looking, from the next slice on. */
    private void searchNetChangeNow(ChangeRequest request) {
        boolean refused = running && !(request instanceof InstructionRequest);
        if (refused || search.going() || !search.canStart(request)) {
            return;
        }
        stopPlaybackForARequest();
        finishStep();
        pauseForPart(); // a pause asked before it began does not end it
        running = false; // a CPU part's button pressed while running: the run ends first, as «Pausar» does
        pendingUnits = 0;
        if (request.backward() || !publicationWaiters.isEmpty()) {
            publishWhereItStands();
            completePublicationWaiters(); // they asked before the search: they do not wait for its end
        }
        startSearch(request, SimulationEngine.STEP_EVENT_BUDGET);
        netChangeProgress = search.progress();
    }

    private void startSearch(ChangeRequest request, int maximumEventsPerInstant) {
        liveValuesBeforeSearch = request.backward() ? Optional.of(engine.liveValueParameters()) : Optional.empty();
        search.start(request, maximumEventsPerInstant);
    }

    /** A search backward that ended tells the live values it gave back; one forward repeats inputs, told as such. */
    private void tellLiveValuesGivenBack() {
        liveValuesBeforeSearch.ifPresent(this::tellRewoundLiveValues);
        liveValuesBeforeSearch = Optional.empty();
    }

    /** All that the windows show is published now: a search is about to take the engine away, maybe to the past. */
    private void publishWhereItStands() {
        long now = nanoClock.getAsLong();
        tellLiveValuesReplayed();
        snapshotDue = true;
        publishSnapshot(now);
        waveformsPublished = false;
        publishEngineState(now);
    }

    /** A slice of the search going on, until the tick's budget is spent. */
    private void advanceSearch() {
        if (search.advance(() -> nanoClock.getAsLong() < tickDeadline)) {
            settleSearch();
        } else {
            netChangeProgress = search.progress();
        }
    }

    /** {@link #stopSearch}, only of the search that very {@code request} asked for, not an equal one's. */
    private void stopSearchOf(ChangeRequest request) {
        if (search.going() && search.progress().request() == request) {
            stopSearch();
        }
    }

    /** Ends the search, if one goes on, as the user stops it. */
    private void stopSearch() {
        if (search.going()) {
            search.stop();
            settleSearch();
        }
    }

    /** The search ended by itself, or was stopped: what it did is published as one step, and how it ended. */
    private void settleSearch() {
        latestNetChange = search.latestReport().orElse(null);
        publishWhatTheSearchDid();
    }

    private void publishWhatTheSearchDid() {
        netChangeProgress = null;
        search.step().ifPresent(this::publishStep);
        tellLiveValuesGivenBack();
        engineStaysWhereItIs();
    }

    /** Something failed, which is said by itself: the search, if one goes on, ends without a report. */
    private void abandonSearch() {
        if (search.going()) {
            search.abandon();
            publishWhatTheSearchDid();
        }
    }

    /** While it looks backward the last snapshot stays, said as running so «Pausar» is at hand. */
    private void showLookingBack() {
        if (!latestSnapshot.running()) {
            latestPendingComponents = Set.of();
            latestSnapshot = latestSnapshot.withRunning(true);
        }
    }

    /**
     * Whether the engine is somewhere in the past and not where the simulation is shown: nothing of it may be
     * published, and it is read through {@link #readShown}.
     */
    private boolean engineInThePast() {
        return playback.playing() || search.inThePast();
    }

    /** What {@code reading} answers of the simulation as it is shown, wherever the engine is. */
    private <T> T readShown(Supplier<T> reading) {
        return search.inThePast() ? search.readingTheStart(reading) : playback.read(reading);
    }

    /**
     * Runs {@code ask}, which changes what a window asks: it is shown of the instant a playback shows, or, while a
     * search looks backward, of where the simulation stands, at once.
     */
    private void windowAsks(Runnable ask) {
        if (!search.inThePast()) {
            playback.windowAsks(ask);
            return;
        }
        search.readingTheStart(() -> {
            ask.run();
            return publishWindows(nanoClock.getAsLong());
        });
    }

    /** The memory map and the Terminal frames as the engine has them now; answers nothing. */
    private Optional<Object> publishWindows(long now) {
        publishMemoryMap(now);
        terminalFrames.publish(engine, now, running);
        return Optional.empty();
    }

    /**
     * An input, or another request that leaves the circuit and the way forward as they are: served between two slices
     * of a search forward, which goes on.
     */
    private record ServedMeanwhile(Runnable work) implements Runnable {
        @Override
        public void run() {
            work.run();
        }
    }

    /**
     * A request that leaves a playback backwards playing, and a search for a net's change going on: it moves neither
     * the engine nor the history, or it looks itself at what is going on.
     */
    private record HarmlessToPlayback(Runnable work) implements Runnable {
        @Override
        public void run() {
            work.run();
        }
    }

    /** What a playback changes of this thread, on it. */
    private final class PlaybackHost implements PlaybackSession.Host {

        @Override
        public void stopRunning() {
            pauseForPart(); // one asked just now would be taken to the past with the engine
            finishStep();
            tellLiveValuesReplayed(); // from here on the engine is the playback's
            latestStep = null; // what the last step did no longer says anything once the simulation moves by itself
            running = false;
            pendingUnits = 0;
            stopMeasuringSpeed(nanoClock.getAsLong()); // the speed it ran forward at says nothing of the playback
        }

        @Override
        public void settle(StepResult wholePlayback) {
            stopMeasuringSpeed(nanoClock.getAsLong()); // running on from here, the window does not count the playback
            publishStep(wholePlayback);
            engineStaysWhereItIs();
        }

        @Override
        public void show(SimulationSnapshot snapshot) {
            latestNextEventTime = OptionalLong.empty();
            latestPendingComponents = Set.of();
            latestSnapshot = snapshot;
        }

        @Override
        public void showWaveforms(WaveformSnapshot waveforms) {
            latestWaveforms = waveforms;
        }

        @Override
        public SimulationSnapshot lastShown() {
            return latestSnapshot;
        }

        @Override
        public Optional<MemoryMapRequest> memoryMapAsked() {
            return Optional.ofNullable(memoryMapRequest);
        }

        @Override
        public void showMemoryMap(MemoryMapFrame frame) {
            latestMemoryMap = frame;
        }

        @Override
        public void tellLiveValuesChangedFrom(Map<String, Map<String, Object>> before) {
            tellRewoundLiveValues(before);
        }
    }

    /** The engine came back from the past, or moved: everything is published anew from where it is. */
    private void engineStaysWhereItIs() {
        snapshotStale = true;
        snapshotDue = true;
        memoryMapStale = true;
        latestHistory = engine.historySummary();
    }

    /** On the simulation thread: when paused, drops a step in progress, rewinds {@code count} and publishes it. */
    private void rewindNow(RewindKind kind, int count) {
        if (running) {
            return;
        }
        stepInProgress = null;
        pendingUnits = 0;
        rewound(kind, count).ifPresent(this::publishStep);
    }

    /** {@code count} rewinds on this thread as one: the step made, the live values given back told to the listener. */
    private Optional<StepResult> rewound(RewindKind kind, int count) {
        Map<String, Map<String, Object>> before = engine.liveValueParameters();
        Optional<RewindResult> result = engine.rewind(kind, count);
        if (result.isPresent()) {
            tellRewoundLiveValues(before);
        }
        return result.map(RewindResult::step);
    }

    /** On the simulation thread: when paused with the history on, drops a step in progress and goes to {@code time}. */
    private void goToTimeNow(long time) {
        if (running || engine.engineHistory().isEmpty()) {
            return;
        }
        stepInProgress = null;
        pendingUnits = 0;
        Map<String, Map<String, Object>> before = engine.liveValueParameters();
        engine.goToTime(time);
        tellRewoundLiveValues(before);
        latestStep = null; // what the last step did says nothing of the instant shown
    }

    private void tellRewoundLiveValues(Map<String, Map<String, Object>> before) {
        Map<String, Map<String, Object>> changed = new LinkedHashMap<>();
        engine.liveValueParameters().forEach((id, parameters) -> {
            if (!parameters.equals(before.get(id))) {
                changed.put(id, parameters);
            }
        });
        if (!changed.isEmpty()) {
            rewoundLiveValuesListener.accept(Map.copyOf(changed));
        }
    }

    /**
     * The last step published by {@link #advanceToNextEvent()}, {@link #advanceToNextClockEdge}, a paused
     * {@link #step} or a paused {@link #interact} since the simulation last moved by itself ({@link #resume()},
     * {@link #playBackward()}); empty before the first, and while it runs.
     */
    public Optional<StepReport> latestStep() {
        return Optional.ofNullable(latestStep);
    }

    /**
     * Why a part last paused the simulation ({@link cl.almejo.vsim.core.component.BehaviorContext#requestPause}),
     * written before the snapshot that shows the pause; empty before the first and after a «Reiniciar». A newer pause
     * has a greater {@link PauseNotice#sequence()}.
     */
    public Optional<PauseNotice> latestPauseNotice() {
        return Optional.ofNullable(latestPauseNotice);
    }

    /**
     * The time of the earliest pending event (empty when the circuit is stable), as of the latest published snapshot.
     * Read it after {@link #latestSnapshot()}: it is written first.
     */
    public OptionalLong latestNextEventTime() {
        return latestNextEventTime;
    }

    /**
     * The components with an event at {@link #latestNextEventTime()} (flat ids, see
     * {@link SimulationEngine#pendingComponents()}), as of the latest published snapshot; empty while running.
     */
    public Set<String> latestPendingComponents() {
        return latestPendingComponents;
    }

    private void publishStep(StepResult result) {
        stepSequence++;
        latestStep = new StepReport(stepSequence, result);
    }

    /**
     * Sets input components (switches, input pins) to the given values like clicks do (M6.1-C: a truth-table row tried
     * in the circuit): queued, applied at the current time with their zero-delay effects; a running simulation goes on
     * from there. An id that is gone or is not an input is skipped, since the circuit may change before it applies.
     */
    public void setInputs(Map<String, Value> values) {
        Map<String, Value> copy = Map.copyOf(values);
        requests.add(new ServedMeanwhile(() -> copy.forEach(this::setInputNow)));
    }

    /** On the simulation thread: sets the input like a click, skipping one that is gone or is not an input. */
    private void setInputNow(String componentId, Value value) {
        skippingAGoneInput(componentId, () -> engine.apply(new SimulationInput.SetInput(componentId, value)));
    }

    /**
     * «Restaurar contenido inicial»: the memory simulated as {@code componentId} goes back to its initial contents;
     * the time and every other part go on (see {@link SimulationEngine#restoreInitialState}). Not an edit of the
     * document, so not an undo step.
     */
    public void restoreMemory(String componentId) {
        requests.add(new ServedMeanwhile(() -> engine.apply(new SimulationInput.RestoreMemory(componentId))));
    }

    /**
     * The words the memory simulated as {@code componentId} holds now, writes included (for «Volcar», the editor's live
     * grid and the AI): completed on the simulation thread once the earlier requests ran, empty when there is no such
     * memory, with the failure when reading it throws ({@link #answer}), and at once with empty when the thread is
     * closed. Never wait for it on the EDT.
     */
    public CompletableFuture<Optional<MemoryContents>> requestMemoryContents(String componentId) {
        return answered(waitingContents, Optional::empty,
                () -> readShown(() -> engine.memory(componentId).map(MemoryBehavior::liveContents)));
    }

    /**
     * What the Terminal simulated as {@code componentId} shows now, for a reader that is not its window (the AI): its
     * screen, the last {@code historyLines} rows of history and the last {@code byteCount} bytes. Completed on the
     * simulation thread once the earlier requests ran, empty when there is no such Terminal, with the failure when
     * reading it throws ({@link #answer}), and at once with empty when the thread is closed. Never wait for it on the
     * EDT.
     */
    public CompletableFuture<Optional<TerminalReading>> requestTerminalReading(String componentId, int historyLines,
                                                                              int byteCount) {
        return answered(waitingReadings, Optional::empty,
                () -> readShown(() -> engine.terminal(componentId).map(terminal ->
                        TerminalReading.of(terminal.screen(), historyLines, byteCount, engine.now()))));
    }

    /**
     * How many bytes the typing queue of the part simulated as {@code componentId} (a Teclado) holds now: completed
     * on the simulation thread once the earlier requests ran, empty when there is no such part or it keeps no queue,
     * with the failure when reading it throws ({@link #answer}), and at once with empty when the thread is closed.
     * Never wait for it on the EDT.
     */
    public CompletableFuture<OptionalInt> requestTypingQueueSize(String componentId) {
        return answered(waitingQueueSizes, OptionalInt::empty,
                () -> readShown(() -> engine.typingQueueSize(componentId)));
    }

    /**
     * What the history of «volver atrás» keeps once the earlier requests ran (for the AI, whose receipts do not carry
     * it): completed on the simulation thread, and at once with the last published summary when the thread is closed.
     * Never wait for it on the EDT.
     */
    public CompletableFuture<HistorySummary> requestHistorySummary() {
        return answered(waitingSummaries, this::latestHistory, this::historyNow);
    }

    /**
     * On the simulation thread: what the history keeps; during a playback, as it began with the instant shown in it,
     * and while a search looks backward, where the simulation stands.
     */
    private HistorySummary historyNow() {
        if (search.inThePast()) {
            return latestHistory;
        }
        return playback.playing() ? playback.historyAtInstantShown(latestHistory) : engine.historySummary();
    }

    /**
     * Queues {@code work}, answered on the simulation thread ({@link #answer}) once the earlier requests ran; kept in
     * {@code waiting} until then, so a close answers it with {@code whenClosed} (at once when closed already).
     */
    private <T> CompletableFuture<T> answered(Set<CompletableFuture<T>> waiting, Supplier<T> whenClosed,
                                              Supplier<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (stopRequested) {
            future.complete(whenClosed.get());
            return future;
        }
        waiting.add(future);
        future.whenComplete((answer, failure) -> waiting.remove(future));
        requests.add(new HarmlessToPlayback(() -> answer(future, work)));
        if (stopRequested) {
            future.complete(whenClosed.get());
        }
        return future;
    }

    /**
     * Completes {@code future} with what {@code work} answers, run on the simulation thread. When the work throws, the
     * future completes with that failure (whoever waits on it gets an answer instead of waiting forever) and the
     * exception goes on, so the tick still shows the failure as before.
     */
    static <T> void answer(CompletableFuture<T> future, Supplier<T> work) {
        try {
            future.complete(work.get());
        } catch (RuntimeException exception) {
            future.completeExceptionally(exception);
            throw exception;
        }
    }

    /**
     * «Iniciar»: a «Avanzar N t» still in progress ends where it got, and a search for a net's change as «Pausar» ends
     * it; {@link #latestStep()} is forgotten.
     */
    public void resume() {
        requests.add(this::resumeNow);
    }

    private void resumeNow() {
        finishStep();
        latestStep = null; // a later pause has no step of its own to tell until the next one
        if (!running) {
            pendingUnits = 0; // what a run fell behind before the pause is not made up for after it
        }
        running = true;
        failure = null;
    }

    /**
     * «Pausar»: also ends a «Avanzar N t» in progress where it got, published as a step ({@link #step}), and a search
     * for a net's change ({@link #stopNetChangeSearch}).
     */
    public void pause() {
        requests.add(() -> {
            finishStep();
            running = false;
        });
    }

    /**
     * Holds the simulation where it is, or lets it go on: nobody is looking at the circuit. While held nothing moves by
     * itself (a run, a playback backward, a «Avanzar N t» or a search for a net's change), the processor is left alone
     * and the requests are served as always. It neither starts nor pauses: the snapshots go on saying what the
     * simulation was doing, which goes on from the same place when it is let go, without making up for the time held.
     */
    public void setHeld(boolean held) {
        requests.add(new HarmlessToPlayback(() -> setHeldNow(held)));
    }

    private void setHeldNow(boolean held) {
        if (this.held != held) {
            this.held = held;
            pendingUnits = 0;
        }
    }

    /**
     * «Avanzar N t»: ignored while running; while paused it is published as a {@link #latestStep()} (M6.1-B). It runs
     * in slices within each tick's real-time budget, like a running simulation (SIM-3: a billion units of a fast clock
     * took a quarter of an hour in one call), so the snapshots show its time moving and the requests after it are
     * served meanwhile: edits and clicks between two slices; «Pausar» and another step end it where it got, published
     * with every net it changed so far («Iniciar» also ends it there), while the AI's steps are refused as while
     * running; one of the engine's limits ends it where it got too; «Reiniciar» and a failure drop it; {@link #close()}
     * stops it within a tick. A step that ends within its first budget publishes exactly what one call did.
     */
    public void step(long duration) {
        requests.add(() -> stepNow(duration));
    }

    /** On the simulation thread: when paused, finishes the step in progress and starts this one. */
    private void stepNow(long duration) {
        if (!running) {
            finishStep();
            stepInProgress = new StepInProgress(engine.now(), Scheduler.later(engine.now(), duration));
            if (!held) {
                advanceStep();
            }
        }
    }

    /** Where a sliced «Avanzar N t» started, the time it ends at and the nets it changed so far. */
    private static final class StepInProgress {
        private final long fromTime;
        private final long targetTime;
        private final Set<String> changedNets = new LinkedHashSet<>();

        private StepInProgress(long fromTime, long targetTime) {
            this.fromTime = fromTime;
            this.targetTime = targetTime;
        }
    }

    /**
     * Runs slices of the step in progress until it reaches its time or the tick's budget is spent (at least one slice,
     * however late the tick is); a step that reaches its time is published ({@link #finishStep()}).
     */
    private void advanceStep() {
        StepInProgress step = stepInProgress;
        long sliceStart = nanoClock.getAsLong();
        while (engine.now() < step.targetTime) {
            long units = Math.min(sliceUnitsBefore(tickDeadline, sliceStart), step.targetTime - engine.now());
            step.changedNets.addAll(engine.advanceBy(units).changedNets());
            long sliceEnd = nanoClock.getAsLong();
            adaptSlice(units, sliceEnd - sliceStart);
            sliceStart = sliceEnd;
            if (sliceEnd >= tickDeadline) {
                break;
            }
        }
        if (engine.now() >= step.targetTime) {
            finishStep();
        }
    }

    /**
     * True while the simulation moves on by itself: running, in a «Avanzar N t» that is still going (SIM-3) or looking
     * for a net's change. The snapshots say it as running, so the window offers «Pausar» to stop it and nothing else
     * steps meanwhile.
     */
    private boolean advancing() {
        return running || stepInProgress != null || search.going();
    }

    /** Ends the step in progress, if any, where it got: published as a step from its start, with its changed nets. */
    private void finishStep() {
        StepInProgress step = stepInProgress;
        if (step == null) {
            return;
        }
        stepInProgress = null;
        publishStep(new StepResult(step.fromTime, engine.now(), step.changedNets, engine.nextEventTime()));
        snapshotDue = true;
    }

    /**
     * Simulated units per real millisecond to aim at; {@link Double#POSITIVE_INFINITY} runs as fast as the engine
     * can. When the engine cannot keep up with a finite speed, the simulation goes as fast as it can instead and
     * never owes the difference: see {@link #achievedUnitsPerMillisecond()}.
     */
    public void setSpeed(double unitsPerMillisecond) {
        if (!(unitsPerMillisecond > 0)) {
            throw new IllegalArgumentException("speed must be positive: " + unitsPerMillisecond);
        }
        requests.add(new HarmlessToPlayback(() -> speed = unitsPerMillisecond));
    }

    /**
     * The chosen speed (a {@link #setSpeed} request counts once it has been handled): what the engine thread aims at,
     * except while {@link #setSteadySound} is on.
     */
    public double speed() {
        return speed;
    }

    /**
     * The units simulated per real millisecond lately (over about a quarter of a second); 0 while paused, and
     * {@link Double#POSITIVE_INFINITY} while running at «Máxima», whose time jumps from event to event (SIM-2).
     */
    public double achievedUnitsPerMillisecond() {
        return achievedUnitsPerMillisecond;
    }

    /** When on, a running simulation pauses as soon as a net that was not shorted becomes shorted (spec §6.12). */
    public void setPauseOnShortCircuit(boolean enabled) {
        requests.add(new HarmlessToPlayback(() -> pauseOnShortCircuit = enabled));
    }

    /** Binds waveform channels (channel id → net id; "" or an unknown id records a gap), applied at the next tick. */
    public void setProbes(Map<String, String> channels) {
        Map<String, String> copy = Map.copyOf(channels);
        requests.add(new ServedMeanwhile(() -> engine.setProbes(copy)));
    }

    /** «Limpiar trazas»: drops every recorded event; the channels go on recording from their current value. */
    public void clearWaveforms() {
        requests.add(new ServedMeanwhile(engine::clearWaveforms));
    }

    /**
     * What the «Mapa de memoria» shows (spec §6): from now on {@link #latestMemoryMap()} answers {@code request} after
     * something ran, at most every 16 ms while running; empty stops the frames. Asking for another memory forgets the
     * accesses it made before (they are not recent for the map); its counts stay.
     */
    public void setMemoryMapRequest(Optional<MemoryMapRequest> request) {
        MemoryMapRequest wanted = request.orElse(null);
        requests.add(new HarmlessToPlayback(() -> windowAsks(() -> setMemoryMapRequestNow(wanted))));
    }

    /** On the simulation thread: aims the memory map at {@code wanted} (null: none), dropping the old frame. */
    private void setMemoryMapRequestNow(MemoryMapRequest wanted) {
        if (wanted != null && (memoryMapRequest == null
                || !memoryMapRequest.componentId().equals(wanted.componentId()))) {
            engine.memory(wanted.componentId()).ifPresent(memory -> memory.accessLog().drainRecent());
        }
        memoryMapRequest = wanted;
        memoryMapStale = true;
        memoryMapPublished = false;
        if (wanted == null) {
            latestMemoryMap = null;
        }
    }

    /**
     * The latest memory map frame: empty without a request, or when what it names is not a memory being simulated.
     * Its {@link MemoryMapFrame#request()} may be an earlier request than the last one set; compare before using it.
     */
    public Optional<MemoryMapFrame> latestMemoryMap() {
        return Optional.ofNullable(latestMemoryMap);
    }

    /**
     * What the window (or another reader) of the Terminal {@link TerminalRequest#componentId()} wants: from now on
     * {@link #latestTerminalFrame(String)} answers {@code request} whenever that screen changes, at most every 16 ms
     * while running. It replaces the earlier request of the same Terminal and leaves the others alone. Its
     * {@link TerminalRequest#bytesSince()} counts for the screen the part has now (a «Reiniciar» later starts the
     * bytes over from the first).
     */
    public void setTerminalRequest(TerminalRequest request) {
        Objects.requireNonNull(request, "request");
        requests.add(new HarmlessToPlayback(() -> windowAsks(() -> terminalFrames.set(request, engine))));
    }

    /** Stops the frames of the Terminal {@code componentId}; its latest frame is forgotten. */
    public void removeTerminalRequest(String componentId) {
        Objects.requireNonNull(componentId, "componentId");
        requests.add(new HarmlessToPlayback(() -> terminalFrames.remove(componentId)));
    }

    /**
     * The latest window frame of the Terminal {@code componentId}: empty without a request for it, or when it is not a
     * Terminal on the circuit. Its {@link TerminalWindowFrame#request()} may be an earlier request than the last one
     * set.
     */
    public Optional<TerminalWindowFrame> latestTerminalFrame(String componentId) {
        return terminalFrames.latest(componentId);
    }

    /**
     * The reader of the Terminal {@code componentId} has every byte up to {@code sequence} of the screen {@code owner}
     * ({@link TerminalWindowFrame#owner()}) in its byte log {@code byteEpoch}
     * ({@link TerminalWindowFrame#byteEpoch()}): later frames of that log leave them out. Not queued (no new
     * snapshot); safe from any thread. An acknowledgement of another screen or another log (one started over or put
     * back by «volver atrás» meanwhile) is ignored.
     */
    public void acknowledgeTerminalBytes(String componentId, long owner, long byteEpoch, long sequence) {
        terminalFrames.acknowledge(componentId, owner, byteEpoch, sequence);
    }

    /**
     * «Limpiar» on the Terminal simulated as {@code componentId}: its screen and history empty as with CLR (see
     * {@link SimulationEngine#clearTerminal}). Not an edit of the document and not a step.
     */
    public void clearTerminal(String componentId) {
        requests.add(new ServedMeanwhile(() -> engine.apply(new SimulationInput.ClearTerminal(componentId))));
    }

    /**
     * «Releer la ROM de caracteres» on the Terminal simulated as {@code componentId} (see
     * {@link SimulationEngine#rereadTerminalGlyphs}). Not an edit of the document and not a step.
     */
    public void rereadTerminalGlyphs(String componentId) {
        requests.add(new ServedMeanwhile(() -> engine.apply(new SimulationInput.RereadGlyphs(componentId))));
    }

    /**
     * The recorded waveforms, republished at most every 16 ms when a trace changes or, with channels, when the
     * simulation time moves.
     */
    public WaveformSnapshot latestWaveforms() {
        return latestWaveforms;
    }

    /**
     * Completes with the published snapshot once every request queued before this call has been applied and its
     * result published: the snapshot and, written before it, the next event time, the pending components and the
     * step. A request that fails publishes the failure first; the ones after it are applied in the next tick. A
     * «Avanzar N t» still in progress ({@link #step}), or a search for a net's change ({@link #searchNetChange}),
     * counts as applied once it ends, is paused or is dropped, or while the simulation is held ({@link #setHeld}).
     * Lets a caller (tests, mainly) wait for a known state instead of polling for one the running simulation may
     * already have moved past. Never completes once the thread is closed; wait with a timeout.
     */
    public CompletableFuture<SimulationSnapshot> published() {
        CompletableFuture<SimulationSnapshot> future = new CompletableFuture<>();
        requests.add(new HarmlessToPlayback(() -> publicationWaiters.add(future)));
        return future;
    }

    // --- Requests with an event budget and a receipt (IA.1 Task 4, A§7) ---
    //
    // Each one is queued like the others and runs on this thread within its budget; its future completes there, right
    // after it ran, with one immutable RequestReport (never a mix of separately published fields). A request that
    // runs out of budget stops at the time it reached and pauses the simulation, so the events left over cannot run
    // away in the free run; nothing is rolled back. The user's own requests above keep their behaviour.

    /**
     * Sets input components one after another in the order given, each with its zero-delay effects before the next
     * (sequential, not simultaneous: A§7), all of them within {@code eventBudget} events. Unlike {@link #setInputs}
     * every input is reported accepted or rejected (an id that is gone, a component that is not an input, a value of
     * another width). Running or paused stays as it was, unless the budget runs out. After the budget runs out the
     * inputs not yet reached are reported rejected.
     */
    public CompletableFuture<RequestReport> setInputsWithin(List<InputAssignment> inputs, long eventBudget) {
        List<InputAssignment> copy = List.copyOf(inputs);
        requirePositiveBudget(eventBudget);
        List<InputOutcome> outcomes = new ArrayList<>();
        CompletableFuture<RequestReport> future = waitingReport();
        requests.add(new ServedMeanwhile(() -> runBudgeted(future, eventBudget, outcomes,
                () -> setAssignments(copy, outcomes))));
        return future;
    }

    /** Sets each input in order, listing in {@code outcomes} what became of it (the rest, when the budget runs out). */
    private void setAssignments(List<InputAssignment> assignments, List<InputOutcome> outcomes) {
        for (InputAssignment input : assignments) {
            try {
                engine.apply(new SimulationInput.SetInput(input.componentId(), input.value()));
                outcomes.add(InputOutcome.accepted(input.componentId()));
            } catch (IllegalArgumentException exception) {
                outcomes.add(InputOutcome.rejected(input.componentId(), String.valueOf(exception.getMessage())));
            } catch (EventBudgetExceededException exception) {
                outcomes.add(new InputOutcome(input.componentId(), true,
                        "set, but the event budget ran out during its zero-delay effects"));
                for (int index = outcomes.size(); index < assignments.size(); index++) {
                    outcomes.add(InputOutcome.rejected(assignments.get(index).componentId(),
                            "not set: the event budget ran out before it"));
                }
                throw exception;
            }
        }
    }

    /**
     * {@code count} times {@link #advanceToNextEvent()}, all within {@code eventBudget} events (and no other per-time
     * limit), stopping early once nothing is pending; paused only, published as one step.
     *
     * @throws IllegalArgumentException when {@code count} or {@code eventBudget} is not positive
     */
    public CompletableFuture<RequestReport> advanceToNextEventWithin(int count, long eventBudget) {
        requirePositive(count, eventBudget);
        return budgetedStep(eventBudget, () -> repeated(count, () -> engine.advanceToNextEvent(Integer.MAX_VALUE)));
    }

    /**
     * {@code count} times {@link #advanceToNextClockEdge(ClockEdgeMode)}, all within {@code eventBudget} events,
     * stopping early when one moves nothing (no clock, nothing pending); paused only, published as one step that names
     * the last edge reached.
     *
     * @throws IllegalArgumentException when {@code count} or {@code eventBudget} is not positive
     */
    public CompletableFuture<RequestReport> advanceToNextClockEdgeWithin(ClockEdgeMode mode, int count,
                                                                        long eventBudget) {
        Objects.requireNonNull(mode, "mode");
        requirePositive(count, eventBudget);
        return budgetedStep(eventBudget, () -> repeated(count, () -> engine.advanceToNextClockEdge(mode,
                SimulationEngine.CLOCK_EDGE_TIME_BUDGET, Integer.MAX_VALUE)));
    }

    private static void requirePositive(int count, long eventBudget) {
        if (count <= 0) {
            throw new IllegalArgumentException("the count must be positive: " + count);
        }
        requirePositiveBudget(eventBudget);
    }

    /**
     * {@code count} steps as one: from the first one's start to the last one's end, with every net that changed and
     * the last one's clock edge. A pause asked on the way (a part's, or an edge step that found no edge) ends it there,
     * as it stops a running simulation.
     */
    private StepResult repeated(int count, Supplier<StepResult> step) {
        StepResult first = step.get();
        StepResult last = first;
        Set<String> changed = new LinkedHashSet<>(first.changedNets());
        for (int done = 1; done < count && (last.time() != last.fromTime() || !last.changedNets().isEmpty())
                && last.nextEventTime().isPresent() && engine.pendingPause().isEmpty(); done++) {
            last = step.get();
            changed.addAll(last.changedNets());
        }
        return new StepResult(first.fromTime(), last.time(), changed, last.nextEventTime(), last.edge());
    }

    /**
     * «Avanzar N t» ({@link #step}) within {@code eventBudget} events; paused only. A time past the largest
     * simulation time is refused.
     *
     * @throws IllegalArgumentException when {@code duration} or {@code eventBudget} is not positive
     */
    public CompletableFuture<RequestReport> stepWithin(long duration, long eventBudget) {
        if (duration <= 0) {
            throw new IllegalArgumentException("the duration must be positive: " + duration);
        }
        requirePositiveBudget(eventBudget);
        CompletableFuture<RequestReport> future = waitingReport();
        requests.add(new HarmlessToPlayback(() -> advanceByNow(future, duration, eventBudget)));
        return future;
    }

    /** On the simulation thread: the AI's «Avanzar N t» within the budget, refused when the time would overflow. */
    private void advanceByNow(CompletableFuture<RequestReport> future, long duration, long eventBudget) {
        if (!engineInThePast() && duration > Long.MAX_VALUE - engine.now()) {
            future.complete(reportOf(RequestReport.Status.REFUSED_TIME_OVERFLOW, engine.now(), 0, List.of()));
            return;
        }
        runStep(future, eventBudget, () -> engine.advanceBy(duration), () -> true);
    }

    /**
     * {@code count} times {@link #rewind}, stopping early when there is nothing earlier to go to (history off or at
     * its oldest step: then nothing moves); paused only, published as one step from where it started to where it got,
     * with every net any of the rewinds changed and the last one's clock edge. The report says how many rewinds ran
     * and no event processed (going back runs nothing forward; rebuilding a past state is not bounded by
     * {@code eventBudget}, which only has to be positive like any step's).
     *
     * @throws IllegalArgumentException when {@code count} or {@code eventBudget} is not positive
     */
    public CompletableFuture<RewindReport> rewindWithin(RewindKind kind, int count, long eventBudget) {
        Objects.requireNonNull(kind, "kind");
        requirePositive(count, eventBudget);
        AtomicInteger rewinds = new AtomicInteger();
        return budgetedStep(eventBudget, () -> rewoundRepeatedly(kind, count, rewinds))
                .thenApply(report -> new RewindReport(report.withEventsProcessed(0), rewinds.get()));
    }

    /** Runs up to {@code count} rewinds, counting in {@code rewinds} the ones that ran, as one step. */
    private StepResult rewoundRepeatedly(RewindKind kind, int count, AtomicInteger rewinds) {
        long fromTime = engine.now();
        Set<String> changed = new LinkedHashSet<>();
        Optional<ClockEdge> edge = Optional.empty();
        for (int done = 0; done < count; done++) {
            Optional<StepResult> step = rewound(kind, 1);
            if (step.isEmpty()) {
                break;
            }
            rewinds.incrementAndGet();
            changed.addAll(step.get().changedNets());
            edge = step.get().edge();
        }
        return new StepResult(fromTime, engine.now(), changed, engine.nextEventTime(), edge);
    }

    /**
     * {@code count} times {@link #searchNetChange}, up to the first that finds no change or at which a part asks for a
     * pause, all within {@code eventBudget} events going forward (going back is not bounded by it and processes none,
     * as {@link #rewindWithin}); paused only, done whole in its turn. Published as one step, when the simulation moved,
     * with the nets that changed at each instant it stopped at, and as {@link #latestNetChange()}. A budget that runs
     * out ends the search where it got, as {@link NetChangeReport.Outcome#STOPPED}.
     *
     * @throws IllegalArgumentException when {@code count} or {@code eventBudget} is not positive
     */
    public CompletableFuture<NetChangeRun> searchNetChangeWithin(NetChangeRequest request, int count,
                                                                 long eventBudget) {
        Objects.requireNonNull(request, "request");
        requirePositive(count, eventBudget);
        NetChangeTally tally = new NetChangeTally();
        return budgetedStep(eventBudget, () -> searchedRepeatedly(request, count, tally), () -> tally.moved)
                .thenApply(report -> new NetChangeRun(request.backward() ? report.withEventsProcessed(0) : report,
                        Optional.ofNullable(tally.last), tally.found));
    }

    /** What the AI's searches of one request did so far; written on the simulation thread before it answers. */
    private static final class NetChangeTally {
        private final Set<String> changedNets = new LinkedHashSet<>();
        private NetChangeReport last;
        private int found;
        private boolean moved;
    }

    private StepResult searchedRepeatedly(NetChangeRequest request, int count, NetChangeTally tally) {
        long fromTime = engine.now();
        pauseForPart(); // a pause asked before it began does not end it
        boolean goesOn = true;
        for (int done = 0; done < count && goesOn && search.canStart(request); done++) {
            searchOnce(request, tally);
            goesOn = tally.last.outcome() == NetChangeReport.Outcome.FOUND && engine.pendingPause().isEmpty();
        }
        return new StepResult(fromTime, engine.now(), tally.changedNets, engine.nextEventTime());
    }

    /** One whole search inside a budgeted run; the budget running out stops it where it got and goes on. */
    private void searchOnce(NetChangeRequest request, NetChangeTally tally) {
        startSearch(request, Integer.MAX_VALUE); // only the budget stops a zero-delay loop
        try {
            search.advance(() -> true);
        } catch (EventBudgetExceededException exception) {
            search.stop();
            throw exception;
        } finally {
            if (!search.going()) {
                count(tally);
            }
        }
        tellLiveValuesGivenBack();
    }

    private void count(NetChangeTally tally) {
        tally.last = search.latestReport().orElseThrow();
        latestNetChange = tally.last;
        if (tally.last.outcome() == NetChangeReport.Outcome.FOUND) {
            tally.found++;
        }
        search.step().ifPresent(step -> {
            tally.moved = true;
            tally.changedNets.addAll(step.changedNets());
        });
    }

    /** {@link #restart} within {@code eventBudget} events (the components' initialization included). */
    public CompletableFuture<RequestReport> restartWithin(FlatCircuit circuit, Map<String, String> channels,
                                                          long eventBudget) {
        Map<String, String> copy = Map.copyOf(channels);
        requirePositiveBudget(eventBudget);
        CompletableFuture<RequestReport> future = waitingReport();
        requests.add(() -> runBudgeted(future, eventBudget, List.of(),
                () -> forgetTimelineAndRestart(circuit, copy)));
        return future;
    }

    /** Forgets the old timeline's step, notice and failure, then restarts the engine (inside a budgeted run). */
    private void forgetTimelineAndRestart(FlatCircuit circuit, Map<String, String> channels) {
        stepInProgress = null;
        latestNetChange = null;
        latestStep = null; // the old timeline's last jump must not come back as «(+N)»
        latestPauseNotice = null;
        failure = null;
        pendingUnits = 0;
        engine.restart(circuit, channels);
    }

    /** A receipt of the state once every earlier request ran: nothing runs (a reading of one instant). */
    public CompletableFuture<RequestReport> report() {
        CompletableFuture<RequestReport> future = waitingReport();
        requests.add(new HarmlessToPlayback(() -> answer(future, () -> reportNow(RequestReport.Status.COMPLETED))));
        return future;
    }

    private static void requirePositiveBudget(long eventBudget) {
        if (eventBudget <= 0) {
            throw new IllegalArgumentException("the event budget must be positive: " + eventBudget);
        }
    }

    /**
     * Thrown into the receipt of a budgeted request that will never run: the thread was closed, or it died, before
     * its turn came.
     */
    public static final class ClosedException extends IllegalStateException {
        public ClosedException() {
            super("The simulation was closed before the request ran");
        }
    }

    /** A receipt future answered when its request runs, or failed with {@link ClosedException} if it never will. */
    private CompletableFuture<RequestReport> waitingReport() {
        CompletableFuture<RequestReport> future = new CompletableFuture<>();
        if (stopRequested) {
            future.completeExceptionally(new ClosedException());
            return future;
        }
        waitingReports.add(future);
        future.whenComplete((report, failure) -> waitingReports.remove(future));
        if (stopRequested) {
            future.completeExceptionally(new ClosedException());
        }
        return future;
    }

    private void failWaitingReports() {
        for (CompletableFuture<RequestReport> future : Set.copyOf(waitingReports)) {
            future.completeExceptionally(new ClosedException());
        }
        for (CompletableFuture<Optional<MemoryContents>> future : Set.copyOf(waitingContents)) {
            future.complete(Optional.empty());
        }
        for (CompletableFuture<Integer> future : Set.copyOf(waitingTyping)) {
            future.complete(0);
        }
        for (CompletableFuture<Optional<TerminalReading>> future : Set.copyOf(waitingReadings)) {
            future.complete(Optional.empty());
        }
        for (CompletableFuture<OptionalInt> future : Set.copyOf(waitingQueueSizes)) {
            future.complete(OptionalInt.empty());
        }
        for (CompletableFuture<HistorySummary> future : Set.copyOf(waitingSummaries)) {
            future.complete(latestHistory);
        }
    }

    /**
     * Runs {@code work} within the budget, running or paused, and answers {@code future}; {@code outcomes} is what the
     * work reports per input (it fills it as it goes). A budget that runs out pauses the simulation.
     */
    private void runBudgeted(CompletableFuture<RequestReport> future, long eventBudget, List<InputOutcome> outcomes,
                             Runnable work) {
        long fromTime = engine.now();
        EventBudgetRun run;
        try {
            run = engine.runWithEventBudget(eventBudget, work);
        } catch (RuntimeException exception) {
            LOGGER.error("Simulation request failed; pausing", exception);
            answerFailed(future, exception, fromTime, outcomes);
            return;
        }
        if (run.exceeded()) {
            running = false;
            stopSearch();
        }
        future.complete(reportOf(run.exceeded() ? RequestReport.Status.BUDGET_EXCEEDED
                : RequestReport.Status.COMPLETED, fromTime, run.eventsProcessed(), outcomes));
    }

    private CompletableFuture<RequestReport> budgetedStep(long eventBudget, Supplier<StepResult> step) {
        return budgetedStep(eventBudget, step, () -> true);
    }

    /** As {@link #budgetedStep(long, Supplier)}, published as a step only when, once it ran, {@code moved} says so. */
    private CompletableFuture<RequestReport> budgetedStep(long eventBudget, Supplier<StepResult> step,
                                                          BooleanSupplier moved) {
        CompletableFuture<RequestReport> future = waitingReport();
        requests.add(new HarmlessToPlayback(() -> runStep(future, eventBudget, step, moved)));
        return future;
    }

    /**
     * Runs one step on this thread within the budget: refused while running, while playing backward, during the user's
     * sliced «Avanzar N t» and while a net's change is looked for (the snapshots say the four as running, and the AI
     * must not end what the user started); otherwise published as {@link #latestStep()} like the user's «Avanzar»,
     * unless it has not {@code moved} (when the budget ran out, without the nets that changed).
     */
    private void runStep(CompletableFuture<RequestReport> future, long eventBudget,
                         Supplier<StepResult> step, BooleanSupplier moved) {
        if (advancing() || playback.playing()) {
            answer(future, () -> reportNow(RequestReport.Status.REFUSED_WHILE_RUNNING));
            return;
        }
        playback.forgetTheEnded();
        long fromTime = engine.now();
        StepResult[] result = new StepResult[1];
        EventBudgetRun run;
        try {
            run = engine.runWithEventBudget(eventBudget, () -> result[0] = step.get());
        } catch (RuntimeException exception) {
            LOGGER.error("Simulation step failed; pausing", exception);
            answerFailed(future, exception, fromTime, List.of());
            return;
        }
        StepResult published = result[0] == null
                ? new StepResult(fromTime, engine.now(), Set.of(), engine.nextEventTime())
                : result[0];
        if (moved.getAsBoolean()) {
            publishStep(published);
        }
        // An edge step that found no edge stopped at a limit (a pause of no part): it failed, like the other limits
        boolean stoppedAtLimit = engine.pendingPause().filter(notice -> !notice.fromPart()).isPresent();
        RequestReport.Status status = run.exceeded() ? RequestReport.Status.BUDGET_EXCEEDED
                : stoppedAtLimit ? RequestReport.Status.FAILED : RequestReport.Status.COMPLETED;
        future.complete(reportOf(status, fromTime, run.eventsProcessed(), List.of()).withClockEdge(published.edge()));
    }

    /**
     * Publishes {@code exception} ({@link #publishFailure}) and answers {@code future} as FAILED. If that throws too
     * (the snapshot of the failed state fails), the future is answered with that exception, which is thrown on to
     * the tick, so the request never waits until {@link #close()}.
     */
    private void answerFailed(CompletableFuture<RequestReport> future, RuntimeException exception, long fromTime,
                              List<InputOutcome> outcomes) {
        try {
            publishFailure(exception);
            future.complete(reportOf(RequestReport.Status.FAILED, fromTime, 0, outcomes));
        } catch (RuntimeException reportFailure) {
            future.completeExceptionally(reportFailure);
            throw reportFailure;
        }
    }

    /** A receipt of what the simulation shows now, with nothing run: never the past the engine may be in. */
    private RequestReport reportNow(RequestReport.Status status) {
        if (!engineInThePast()) {
            return reportOf(status, engine.now(), 0, List.of());
        }
        SimulationSnapshot shown = playback.playing() ? playback.shown() : latestSnapshot.withRunning(true);
        return new RequestReport(status, shown, readShown(engine::nextEventTime), shown.time(), 0,
                List.of(), Optional.empty(), Optional.ofNullable(latestPauseNotice));
    }

    /**
     * The receipt of the engine's state now; called on this thread right after a request. A pause a part asked for
     * during it is taken first ({@link #pauseForPart}), so the receipt says the simulation stopped and why.
     */
    private RequestReport reportOf(RequestReport.Status status, long fromTime, long eventsProcessed,
                                   List<InputOutcome> inputs) {
        pauseForPart();
        SimulationSnapshot snapshot = engine.snapshot().withRunning(advancing())
                .withFailure(Optional.ofNullable(failure));
        return new RequestReport(status, snapshot, engine.nextEventTime(), fromTime, eventsProcessed, inputs,
                Optional.empty(), Optional.ofNullable(latestPauseNotice));
    }

    /** For tests: whether the loop goes on at once instead of leaving the processor alone for a moment. */
    boolean saturated() {
        return saturated;
    }

    /** For measurements: rough bytes «Reproducir hacia atrás» holds now; 0 while it does not play. */
    long playbackBytes() {
        return playback.estimatedBytes();
    }

    /** For tests: requests queued and not yet applied. */
    int pendingRequests() {
        return requests.size();
    }

    public SimulationSnapshot latestSnapshot() {
        return latestSnapshot;
    }

    void tick() {
        long now = nanoClock.getAsLong();
        tickDeadline = now + TICK_BUDGET_NANOS;
        long elapsedNanos = firstTick ? 0 : now - lastTickNanos;
        firstTick = false;
        lastTickNanos = now;
        runThisTick = false;
        try {
            serveRequests();
            pauseForPart();
            passOnTheShortReserve();
            moveOn(elapsedNanos, now);
            publishShown(now);
            deliverSound(elapsedNanos, now);
        } catch (RuntimeException exception) {
            LOGGER.error("Simulation failed; pausing", exception);
            playback.abandon();
            publishFailure(exception);
        }
        if (!engineInThePast()) {
            tellLiveValuesReplayed();
            publishEngineState(now);
        }
        if (held || stepInProgress == null && !search.going()) {
            completePublicationWaiters();
        }
    }

    /** The sound of this tick goes to the listener: forward after a run, reversed in a playback; else it is dropped. */
    private void deliverSound(long elapsedNanos, long now) {
        Map<String, int[]> sound = Map.of();
        if (playback.playing()) {
            sound = playback.takeSound();
        } else if (runThisTick) {
            sound = engine.takeSound();
        } else {
            engine.discardSound();
        }
        if (!sound.isEmpty()) {
            soundListener.accept(sound);
        }
        if (!runThisTick) {
            steadySpeed.interrupted();
        } else if (steadySpeed.isOn()) {
            boolean changed = steadySpeed.ran(elapsedNanos, nanoClock.getAsLong() - now, unitsThisTick,
                    SteadySpeed.samplesIn(sound));
            publishSteadySound(changed);
        }
    }

    private void passOnTheShortReserve() {
        if (soundReserveShort) {
            soundReserveShort = false;
            steadySpeed.reserveShort();
        }
    }

    private void publishSteadySound(boolean changed) {
        steadySoundShare = steadySpeed.share();
        if (changed) {
            steadySoundListener.accept(steadySoundShare.orElseThrow());
        }
    }

    private void completePublicationWaiters() {
        SimulationSnapshot published = latestSnapshot;
        publicationWaiters.forEach(waiter -> waiter.complete(published));
        publicationWaiters.clear();
    }

    /** What moves by itself moves on, within the tick's budget: a playback, a run, a step or a search. */
    private void moveOn(long elapsedNanos, long now) {
        if (held) {
            stopMeasuringSpeed(now);
            saturated = false;
            return;
        }
        if (playback.playing()) {
            playback.moveBackFor(elapsedNanos, speed, now);
            saturated = playback.goesOnAtOnce(speed);
            return;
        }
        if (running) {
            long before = engine.now();
            advanceFor(elapsedNanos, steadySpeed.aim(speed));
            unitsThisTick = engine.now() - before;
            runThisTick = true;
            snapshotStale = true;
            pauseForPart();
            return;
        }
        stopMeasuringSpeed(now);
        if (stepInProgress != null) {
            advanceStep();
        } else if (search.going()) {
            advanceSearch();
        } else {
            saturated = false; // a paused engine leaves the processor
            return;
        }
        snapshotStale = true;
        pauseForPart();
        saturated = advancing(); // a step or a search goes on at once
    }

    /** Publishes the snapshot of what is shown now, which is never the past a search looks at. */
    private void publishShown(long now) {
        if (playback.playing()) {
            playback.publish(now);
        } else if (search.inThePast()) {
            showLookingBack();
        } else if (snapshotStale) {
            publishSnapshot(now);
        }
    }

    /**
     * A logged click repeated going forward after a rewind gives its «Valor» back to the document, as a rewind does.
     */
    private void tellLiveValuesReplayed() {
        Map<String, Map<String, Object>> values = engine.takeLiveValuesReplayed();
        if (!values.isEmpty()) {
            rewoundLiveValuesListener.accept(Map.copyOf(values));
        }
    }

    /**
     * Serves what waits, up to the first rewind, travel to a time or search for a net's change: it is shown in this
     * tick and the rest waits for the next one. With F4 held, or the waveforms dragged, and a landing slower than the
     * key's repeat or the mouse there is always another one waiting, and nothing would be shown until the user lets go.
     */
    private void serveRequests() {
        boolean landed = false;
        while (!landed) {
            Optional<Runnable> request = requests.poll();
            if (request.isEmpty()) {
                return;
            }
            boolean searching = search.going();
            serve(request.get());
            landed = request.get() instanceof QueuedRewind || request.get() instanceof QueuedTravel
                    || !searching && search.going();
        }
    }

    private void serve(Runnable request) {
        if (!(request instanceof HarmlessToPlayback || request instanceof QueuedNetChangeSearch)) {
            stopPlaybackForARequest();
            if (search.inThePast() || !(request instanceof ServedMeanwhile)) {
                stopSearch();
            }
        }
        long stepBefore = stepSequence;
        runNoticingHistory(request);
        lookAtWhatARequestChanged(stepBefore);
        snapshotStale = true;
        snapshotDue = true;
        sliceUnits = INITIAL_SLICE_UNITS;
    }

    /** An input served while looking forward may have changed the net looked at: the search ends there. */
    private void lookAtWhatARequestChanged(long stepBefore) {
        if (search.going() && !search.inThePast()) {
            boolean toldItsNets = stepSequence != stepBefore && latestStep != null;
            search.lookAgain(toldItsNets ? latestStep.result().changedNets() : Set.of());
            if (!search.going()) {
                settleSearch();
            }
        }
    }

    /** A request that moves or changes the simulation is served where the playback is, which stops first. */
    private void stopPlaybackForARequest() {
        try {
            playback.stopForARequest();
        } catch (RuntimeException exception) {
            // the instant shown could not be simulated again: the failure is said, the request is served where it began
            LOGGER.error("The playback could not stop at the instant shown; pausing where it began", exception);
            publishFailure(exception);
        }
    }

    /** The history, the waveforms, the memory map and the Terminal frames as the engine has them now. */
    private void publishEngineState(long now) {
        latestHistory = engine.historySummary();
        // Also after a failure: the channels of a rejected circuit are still bound and shown.
        publishWaveforms(now);
        publishWindows(now);
    }

    /**
     * Runs {@code request}, then publishes what it did to the history: a clearing (an edit, «Reiniciar», switched off)
     * when the history kept something to lose, a discarded future, and the new summary; also when it throws.
     */
    private void runNoticingHistory(Runnable request) {
        boolean keptSomething = historyKeepsSomething();
        try {
            request.run();
        } finally {
            noticeHistory(keptSomething);
        }
    }

    private boolean historyKeepsSomething() {
        HistorySummary summary = engine.historySummary();
        return summary.canRewind() || summary.hasFuture();
    }

    private void noticeHistory(boolean keptSomething) {
        Optional<HistoryClearReason> cleared = engine.takeHistoryCleared();
        boolean discarded = engine.takeFutureDiscarded();
        if (cleared.isPresent() && keptSomething) {
            publishHistoryNotice(cleared);
        } else if (discarded) {
            publishHistoryNotice(Optional.empty());
        }
        if (!engineInThePast()) { // a playback shows the history as it was when it began, and so does a search
            latestHistory = engine.historySummary();
        }
    }

    private void publishHistoryNotice(Optional<HistoryClearReason> cleared) {
        historyNoticeSequence++;
        latestHistoryNotice = new HistoryNotice(historyNoticeSequence, cleared);
    }

    /**
     * Advances the engine by the units owed for {@code elapsedNanos} at the speed {@code aim} (all it can at an
     * unlimited one), in slices, until they are done or the tick's real-time budget is spent. What the engine could
     * not run in time is dropped rather than owed: the simulation then goes as fast as the engine can, and every tick
     * stays short enough to publish a frame and serve the requests. At an unlimited speed the time jumps from event to
     * event and does not move while nothing is pending ({@link SimulationEngine#advanceThroughEventsUntilPause}); a
     * finite one keeps real time, idle or not. Only the steady speed of «Sonido continuo» owes a little: a late tick
     * is made up for in the next ones, or the sound would lack what it dropped.
     */
    private void advanceFor(long elapsedNanos, double aim) {
        boolean unlimited = Double.isInfinite(aim);
        if (!unlimited) {
            double elapsedMilliseconds = Math.min(elapsedNanos / (double) NANOS_PER_MILLISECOND,
                    MAXIMUM_MILLISECONDS_PER_TICK);
            pendingUnits += elapsedMilliseconds * aim;
        }
        long sliceStart = nanoClock.getAsLong();
        if (!unlimited && Double.isInfinite(achievedUnitsPerMillisecond)) {
            stopMeasuringSpeed(sliceStart); // from «Máxima» to a finite speed: measured again from here
        }
        long deadline = sliceStart + TICK_BUDGET_NANOS;
        long advanced = 0;
        saturated = false;
        while (unlimited ? engine.nextEventTime().isPresent() : pendingUnits >= 1) {
            long units = sliceUnitsBefore(deadline, sliceStart);
            if (!unlimited) {
                units = Math.min((long) pendingUnits, units);
            }
            long before = engine.now();
            boolean pausedByPart = unlimited
                    ? engine.advanceThroughEventsUntilPause(units)
                    : engine.advanceUntilPause(units);
            advanced += engine.now() - before;
            if (!unlimited) {
                pendingUnits -= units;
            }
            long sliceEnd = nanoClock.getAsLong();
            adaptSlice(units, sliceEnd - sliceStart);
            sliceStart = sliceEnd;
            if (pausedByPart) {
                pendingUnits = 0;
                break;
            }
            if (sliceEnd >= deadline) {
                saturated = unlimited ? engine.nextEventTime().isPresent() : pendingUnits >= 1;
                break;
            }
        }
        if (steadySpeed.share().isPresent()) {
            pendingUnits = Math.min(pendingUnits, aim * SteadySpeed.DEBT_MILLISECONDS);
        } else if (pendingUnits >= 1) {
            pendingUnits -= Math.floor(pendingUnits);
        }
        if (unlimited) {
            // SIM-2: at «Máxima» the time jumps from event to event, so the units per millisecond would count the jumps
            // (a slow clock would read as a huge ×); the speed achieved is said as the maximum, not measured.
            achievedUnitsPerMillisecond = Double.POSITIVE_INFINITY;
        } else {
            measureSpeed(advanced, sliceStart);
        }
    }

    /** A slice is sized for {@link #SLICE_TARGET_NANOS}; the last one, for the time left before {@code deadline}. */
    private long sliceUnitsBefore(long deadline, long sliceStart) {
        return Math.max(1, Math.min(sliceUnits, sliceUnits * (deadline - sliceStart) / SLICE_TARGET_NANOS));
    }

    /**
     * A part asked to pause ({@link SimulationEngine#takePauseRequest()}): the simulation stops where the engine
     * stopped, the notice is published before the snapshot that shows the pause, and the snapshot goes out at once.
     * Asked while paused (a step), it only publishes the notice. One that a photo of the past was taken with is not
     * asked now.
     */
    private void pauseForPart() {
        if (!engineInThePast()) {
            engine.takePauseRequest().ifPresent(this::pauseFor);
        }
    }

    private void pauseFor(PauseNotice notice) {
        if (running) {
            LOGGER.info("Part {} asked to pause at t = {}", notice.componentId(), notice.time());
        }
        running = false;
        if (search.going()) {
            search.pausedByAPart();
            settleSearch();
        }
        latestPauseNotice = notice;
        snapshotStale = true;
        snapshotDue = true;
    }

    /**
     * Re-aims the next slice at {@link #SLICE_TARGET_NANOS} of real time from how long the last one took. It shrinks
     * as much as needed but grows at most twofold: a circuit's work comes in bursts (a clock edge and its cascade),
     * so a slice that happened to hold none says little about the next one.
     */
    private void adaptSlice(long units, long tookNanos) {
        double aimed = units * (double) SLICE_TARGET_NANOS / Math.max(1, tookNanos);
        long ceiling = Math.min(2 * sliceUnits, MAXIMUM_SLICE_UNITS);
        sliceUnits = (long) Math.max(1, Math.min(aimed, ceiling));
    }

    /** Averages the units run per real millisecond over {@link #SPEED_WINDOW_NANOS}. */
    private void measureSpeed(long advanced, long now) {
        speedWindowUnits += advanced;
        long window = now - speedWindowStartNanos;
        if (window >= SPEED_WINDOW_NANOS) {
            achievedUnitsPerMillisecond = speedWindowUnits * (double) NANOS_PER_MILLISECOND / window;
            speedWindowUnits = 0;
            speedWindowStartNanos = now;
        }
    }

    private void stopMeasuringSpeed(long now) {
        achievedUnitsPerMillisecond = 0;
        speedWindowUnits = 0;
        speedWindowStartNanos = now;
    }

    /**
     * Publishes the engine's state. While running, or during a «Avanzar N t» in slices, the snapshot is rebuilt at
     * most every {@link #SNAPSHOT_INTERVAL_NANOS}, and only when some event ran since the last one (a frame could not
     * show more); between rebuilds only its time moves. A request, a pause and a failure publish at once what they did.
     */
    private void publishSnapshot(long now) {
        long interval = Math.max(SNAPSHOT_INTERVAL_NANOS, SNAPSHOT_COST_SHARE * snapshotCostNanos);
        boolean due = snapshotDue || !advancing() || now - lastSnapshotNanos >= interval;
        boolean changed = snapshotDue || !advancing() || engine.eventsRun() != eventsAtSnapshot;
        if (due && changed) {
            long before = nanoClock.getAsLong();
            SimulationSnapshot snapshot = engine.snapshot();
            snapshotCostNanos = nanoClock.getAsLong() - before;
            pauseOnNewShortCircuit(snapshot);
            latestNextEventTime = engine.nextEventTime();
            latestPendingComponents = advancing() ? Set.of() : engine.pendingComponents();
            latestSnapshot = snapshot.withRunning(advancing()).withFailure(Optional.ofNullable(failure));
            snapshotStale = false;
            snapshotDue = false;
            lastSnapshotNanos = now;
            eventsAtSnapshot = engine.eventsRun();
            memoryMapStale = true;
        } else if (latestSnapshot.time() != engine.now()) {
            latestSnapshot = latestSnapshot.withTime(engine.now());
            latestNextEventTime = engine.nextEventTime();
        }
    }

    private void pauseOnNewShortCircuit(SimulationSnapshot snapshot) {
        Set<String> current = snapshot.shortCircuits().stream()
                .map(ShortCircuit::netId)
                .collect(Collectors.toUnmodifiableSet());
        boolean appeared = !shortCircuitNets.containsAll(current);
        shortCircuitNets = current;
        if (appeared && pauseOnShortCircuit && running) {
            running = false;
            LOGGER.info("Short circuit detected at t = {}; pausing", snapshot.time());
        }
    }

    private void publishWaveforms(long nowNanos) {
        if (waveformsPublished && nowNanos - lastWaveformPublishNanos < WAVEFORM_PUBLISH_INTERVAL_NANOS) {
            return;
        }
        WaveformSnapshot published = latestWaveforms;
        boolean moved = engine.hasWaveformChannels() && engine.now() != published.time();
        if (engine.waveformVersion() != published.version() || moved) {
            latestWaveforms = engine.waveforms();
            waveformsPublished = true;
            lastWaveformPublishNanos = nowNanos;
        }
    }

    /**
     * Publishes a frame when something ran since the last one: while running at most every 16 ms (the snapshots go on
     * being republished, so the map catches up); while paused at once, with the snapshot of the step or click that
     * changed it, since no later snapshot may come to make the map look again.
     */
    private void publishMemoryMap(long nowNanos) {
        MemoryMapRequest request = memoryMapRequest;
        if (request == null || !memoryMapStale || running && memoryMapPublished
                && nowNanos - lastMemoryMapPublishNanos < MEMORY_MAP_PUBLISH_INTERVAL_NANOS) {
            return;
        }
        Optional<MemoryBehavior> memory = engine.memory(request.componentId());
        latestMemoryMap = memory.map(found -> MemoryMapFrame.capture(found.liveImage(), request,
                found.accessLog().drainRecent(), engine.now())).orElse(null);
        memoryMapStale = false;
        memoryMapPublished = true;
        lastMemoryMapPublishNanos = nowNanos;
    }

    private void publishFailure(Throwable throwable) {
        abandonSearch();
        if (throwable instanceof SimulationLimitException limit) {
            pauseAtLimit(limit);
            return;
        }
        running = false;
        stepInProgress = null;
        failure = throwable.getMessage() == null
                ? throwable.getClass().getSimpleName()
                : throwable.getClass().getSimpleName() + ": " + throwable.getMessage();
        latestNextEventTime = engine.nextEventTime();
        latestPendingComponents = engine.pendingComponents();
        latestSnapshot = latestSnapshot.withRunning(false).withFailure(Optional.of(failure));
    }

    /**
     * The engine reached one of its limits: the simulation pauses where the engine stopped, like at a part's pause, and
     * says why with a {@link PauseNotice} of no part in the user's words (never an English failure), published with a
     * snapshot of that state at once. A «Avanzar N t» in progress ends where it got, published as a step, as «Pausar»
     * ends it.
     */
    private void pauseAtLimit(SimulationLimitException limit) {
        LOGGER.info("Simulation reached a limit at t = {}; pausing: {}", limit.time(), limit.getMessage());
        running = false;
        try {
            finishStep();
        } catch (RuntimeException exception) {
            LOGGER.error("Could not publish the step cut by a limit", exception);
        } finally {
            stepInProgress = null;
        }
        latestPauseNotice = engine.limitNotice(limit);
        snapshotStale = true;
        snapshotDue = true;
        publishSnapshot(nanoClock.getAsLong());
    }

    private void loop() {
        while (!stopRequested) {
            try {
                tick();
            } catch (Throwable throwable) {
                LOGGER.error("Simulation thread failed", throwable);
                publishFailure(throwable);
                if (throwable instanceof Error) {
                    failWaitingReports();
                    return;
                }
            }
            if (!saturated) {
                LockSupport.parkNanos(PARK_NANOS); // an idle engine leaves the processor alone; a saturated one goes on
            }
        }
        abandonSearch();
    }

    boolean isAlive() {
        Thread current;
        synchronized (this) {
            current = thread;
        }
        return current != null && current.isAlive();
    }

    @Override
    public void close() {
        stopRequested = true;
        Thread current;
        synchronized (this) {
            current = thread;
        }
        if (current != null) {
            try {
                current.join(closeTimeoutMillis);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            if (current.isAlive()) {
                LOGGER.warn("Simulation thread did not stop within {} ms; interrupting it", closeTimeoutMillis);
                current.interrupt();
            }
        } else {
            abandonSearch(); // the thread never ran: nothing else touches the engine
        }
        failWaitingReports();
    }
}
