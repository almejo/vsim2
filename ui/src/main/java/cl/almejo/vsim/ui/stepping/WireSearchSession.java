package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.ChangeRequest;
import cl.almejo.vsim.core.simulation.NetChangeProgress;
import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.FrameTicker;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * The search for a wire's change this view asked for, from the request to its end (spec
 * 2026-12-16-hasta-que-cambie-un-cable §3.3, §3.4): the strip over the circuit once it takes more than 0.3 s, and the
 * notice of how it ended. The simulation thread says what happens ({@link Engine}); a ticker polls it, so nothing
 * depends on a snapshot being published (a search backward publishes none). It tells this view's search from the AI's
 * and another view's by the request and the report's sequence: only its own get a strip or a notice. The notice of a
 * search that was stopped is said only when the user stopped it (Esc, the button or «Pausar»): an edit or another
 * order that ended it says nothing. EDT only.
 */
final class WireSearchSession {

    /** The strip appears only when a search lasts, so a quick one does not flash. */
    static final long STRIP_DELAY_MILLISECONDS = 300;
    /** A request the engine never started (it ignored it) is forgotten after this. */
    private static final long IGNORED_AFTER_MILLISECONDS = 2_000;

    /** The simulation thread, as far as a search is concerned. */
    interface Engine {
        void search(NetChangeRequest request);

        /** Stops the search {@code request} (that very object) asked for, begun or not, and no other. */
        void stop(NetChangeRequest request);

        Optional<NetChangeReport> latest();

        Optional<NetChangeProgress> progress();

        /** How many times the user paused so far (not the AI, not the drag of the waveforms). */
        long userPauses();

        static Engine of(OpenDocument openDocument) {
            return new Engine() {
                @Override
                public void search(NetChangeRequest request) {
                    openDocument.searchNetChange(request);
                }

                @Override
                public void stop(NetChangeRequest request) {
                    openDocument.stopNetChangeSearch(request);
                }

                @Override
                public Optional<NetChangeReport> latest() {
                    return openDocument.latestNetChange();
                }

                @Override
                public Optional<NetChangeProgress> progress() {
                    return openDocument.netChangeProgress();
                }

                @Override
                public long userPauses() {
                    return openDocument.userPauses();
                }
            };
        }
    }

    /** The strip over the circuit. */
    interface Strip {
        /** Shows {@code text}, or only changes it when it is shown; {@code onStop} is what its button does. */
        void show(String text, Runnable onStop);

        /** Takes it away; twice is once. */
        void hide();
    }

    private final Engine engine;
    private final Strip strip;
    private final Consumer<String> notices;
    private final FrameTicker ticker;
    private final LongSupplier clock;
    private NetChangeRequest issued;
    /** The last one asked for, kept once forgotten: the engine may still begin it. */
    private NetChangeRequest lastIssued;
    private long sequenceAtIssue;
    private long pausesAtIssue;
    private long issuedAt;
    private boolean started;
    private boolean stoppedByUser;

    WireSearchSession(Engine engine, Strip strip, Consumer<String> notices, FrameTicker ticker, LongSupplier clock) {
        this.engine = Objects.requireNonNull(engine, "engine");
        this.strip = Objects.requireNonNull(strip, "strip");
        this.notices = Objects.requireNonNull(notices, "notices");
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Asks the engine for {@code request}; ignored while this view's last one has neither ended nor expired, also
     * while the engine has not begun it (a held key never piles up).
     */
    void start(NetChangeRequest request) {
        if (going()) {
            return;
        }
        // the same one again is the same object: the engine may begin the first, forgotten, and ignore the second
        issued = request.equals(lastIssued) ? lastIssued : request;
        lastIssued = issued;
        sequenceAtIssue = engine.latest().map(NetChangeReport::sequence).orElse(0L);
        pausesAtIssue = engine.userPauses();
        issuedAt = clock.getAsLong();
        started = false;
        stoppedByUser = false;
        engine.search(issued);
        ticker.start(this::poll);
    }

    /**
     * Whether this view's search is going on, or asked and not begun yet by the engine (it is forgotten if the engine
     * ignores it): what Esc, the strip and a new request look at.
     */
    boolean going() {
        return issued != null && (mine(engine.progress()).isPresent() || waitingForTheEngine());
    }

    private boolean waitingForTheEngine() {
        return !started && clock.getAsLong() - issuedAt <= IGNORED_AFTER_MILLISECONDS;
    }

    /** Esc, the strip's button: the engine stops it, and the end says so. */
    void stopByUser() {
        if (issued != null) {
            stoppedByUser = true;
            engine.stop(issued);
        }
    }

    /** One look at the engine: the strip while it goes on, the notice when it ended. Called by the ticker. */
    void poll() {
        if (issued == null) {
            return;
        }
        Optional<NetChangeReport> report = engine.latest()
                .filter(latest -> latest.sequence() > sequenceAtIssue && isMine(latest.request()));
        Optional<NetChangeProgress> progress = mine(engine.progress());
        if (report.isPresent()) {
            ended(report.get());
        } else if (progress.isPresent()) {
            started = true;
            showStripWhenItLasts(progress.get());
        } else if (started || clock.getAsLong() - issuedAt > IGNORED_AFTER_MILLISECONDS) {
            forget(); // no report: a failure or «Reiniciar» ended it, which they say by themselves
        }
    }

    private Optional<NetChangeProgress> mine(Optional<NetChangeProgress> progress) {
        return progress.filter(candidate -> isMine(candidate.request()));
    }

    /** The very request this view asked for: an equal one is another view's on the same wire. */
    private boolean isMine(ChangeRequest request) {
        return request == issued;
    }

    private void showStripWhenItLasts(NetChangeProgress progress) {
        if (clock.getAsLong() - issuedAt >= STRIP_DELAY_MILLISECONDS) {
            strip.show(NetChangeText.searching(progress), this::stopByUser);
        }
    }

    private void ended(NetChangeReport report) {
        boolean byUser = stoppedByUser || engine.userPauses() > pausesAtIssue;
        forget(); // the strip goes before the notice: both sit at the top centre
        if (report.outcome() != NetChangeReport.Outcome.STOPPED || byUser) {
            NetChangeText.of(report).ifPresent(notices);
        }
    }

    private void forget() {
        issued = null;
        ticker.stop();
        strip.hide();
    }

    /** Stops its own search, if it still goes on, and takes the strip and the ticker away; twice is once. */
    void dispose() {
        if (issued != null) {
            engine.stop(issued);
        }
        forget();
    }
}
