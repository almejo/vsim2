package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.simulation.PlaybackInstant;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.SimulationThread;

import javax.swing.SwingUtilities;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Keeps a document and «Reproducir hacia atrás» at the same instant. While the history plays, the document follows the
 * switches' values of the instants shown, so a command made meanwhile starts from what the canvas shows. Before the
 * first request of the user that moves or changes the simulation, {@link #stop()} stops the playback at the instant the
 * document is at, so that request finds both as if the user had pressed «Pausar» first: nothing is written back
 * after it. On the EDT (synchronized only for the tests that use a document from their own thread).
 */
final class PlaybackFollower {

    private final SimulationThread simulation;
    /** Writes live values (raw parameters by component id) into the document, with no undo step. */
    private final Consumer<Map<String, Map<String, Object>>> liveValuesWriter;
    private final AtomicBoolean followQueued = new AtomicBoolean();
    /** What was shown where the playback was last told to stop, until the simulation publishes it. */
    private final AtomicReference<SimulationSnapshot> stoppingAt = new AtomicReference<>();
    /** A playback was asked for and, as far as the document knows, it has not ended. */
    private boolean playing;
    /** The number of the first playback asked for since the last {@link #stop()}. */
    private long firstAsked;
    /** What the simulation showed when it was asked for. */
    private SimulationSnapshot beforePlaying = SimulationSnapshot.EMPTY;
    /** The instant whose live values the document has; empty until the first one, at the values it began with. */
    private Optional<PlaybackInstant> followed = Optional.empty();

    PlaybackFollower(SimulationThread simulation, Consumer<Map<String, Map<String, Object>>> liveValuesWriter) {
        this.simulation = Objects.requireNonNull(simulation, "simulation");
        this.liveValuesWriter = Objects.requireNonNull(liveValuesWriter, "liveValuesWriter");
        simulation.setPlaybackListener(this::followLater);
    }

    /** Asks for the playback; while one plays it goes on. */
    synchronized void play() {
        SimulationSnapshot shown = simulation.latestSnapshot();
        long asked = simulation.playBackward();
        if (!playing) {
            playing = true;
            beforePlaying = shown;
            firstAsked = asked;
            followed = Optional.empty();
        }
    }

    /** On the simulation thread: one visit of the EDT however many instants were shown since the last one. */
    private void followLater() {
        if (followQueued.compareAndSet(false, true)) {
            SwingUtilities.invokeLater(this::follow);
        }
    }

    private synchronized void follow() {
        followQueued.set(false);
        if (playing) {
            latestInstant().ifPresent(this::follow);
        }
    }

    private void follow(PlaybackInstant instant) {
        if (followed.filter(instant::hasTheLiveValuesOf).isEmpty()) {
            liveValuesWriter.accept(instant.liveValues());
        }
        followed = Optional.of(instant);
        playing = instant.playing();
    }

    private Optional<PlaybackInstant> latestInstant() {
        return simulation.latestPlaybackInstant().filter(instant -> instant.playback() >= firstAsked);
    }

    /**
     * Stops a playback going on: at the last instant shown, or at the one the document follows when the switches had
     * other values there (the document did not hear of it yet). Nothing happens when none plays.
     */
    synchronized void stop() {
        if (!playing) {
            return;
        }
        playing = false;
        Optional<PlaybackInstant> instant = latestInstant()
                .filter(latest -> followed.filter(latest::hasTheLiveValuesOf).isPresent()).or(() -> followed);
        simulation.stopPlaybackAt(firstAsked, instant);
        SimulationSnapshot shown = instant.map(PlaybackInstant::snapshot).orElse(beforePlaying);
        stoppingAt.set(shown);
        simulation.published().thenRun(() -> stoppingAt.compareAndSet(shown, null));
    }

    /** What the simulation shows, or will once a playback being stopped is. */
    SimulationSnapshot shownSnapshot() {
        SimulationSnapshot stopping = stoppingAt.get();
        return stopping != null ? stopping : simulation.latestSnapshot();
    }
}
