package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.StepReport;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import cl.almejo.vsim.ui.actions.StepReasons;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.KeyNames;

import javax.swing.KeyStroke;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Takes the simulation of one waveform panel along with the line of now while it is dragged ({@link NowDrag}), and
 * looks after what the panel shows meanwhile: the line where the mouse put it until the waveforms of that instant
 * arrive, the cursor with it when it was exactly at now, and «Seguir» waiting. Once the drag ends the view stays held
 * until the simulation moves in any other way ({@link #look()}); that the last instant asked for arrives late is not
 * one. EDT only.
 */
final class NowTravel implements NowDrag.Stage {

    private static final String ADVANCE_ID = "simulation.advance";

    private final OpenDocument openDocument;
    private final TimeAxis axis;
    private final Supplier<WaveformSnapshot> displayed;
    private final Runnable changed;
    private NowDrag drag;
    private Consumer<String> notices = notice -> { };
    private Supplier<Optional<KeyStroke>> advanceKey = Optional::empty;
    /** Where the line is while it does not stand at the displayed waveforms' time. */
    private Optional<Long> place = Optional.empty();
    /** The snapshot with the last instant asked for, once a drag ended; empty while none waits or holds the view. */
    private Optional<CompletableFuture<SimulationSnapshot>> landing = Optional.empty();
    private boolean cursorGoesAlong;
    /** Whether the simulation was seen at rest since the drag began: from then on, running is somebody else's doing. */
    private boolean seenAtRest;
    private long stepsBefore;
    private long clearingsBefore;

    /**
     * @param displayed the waveforms the panel shows now
     * @param changed   the line, the cursor or the view moved: the panel paints them
     */
    NowTravel(OpenDocument openDocument, TimeAxis axis, Supplier<WaveformSnapshot> displayed, Runnable changed) {
        this.openDocument = Objects.requireNonNull(openDocument, "openDocument");
        this.axis = Objects.requireNonNull(axis, "axis");
        this.displayed = Objects.requireNonNull(displayed, "displayed");
        this.changed = Objects.requireNonNull(changed, "changed");
        useTicker(FrameTicker.swing(NowDrag.FRAME_MILLISECONDS), System::currentTimeMillis);
    }

    /** Replaces what moves the view at the sides, so tests never wait. */
    void useTicker(FrameTicker ticker, LongSupplier clock) {
        drag = new NowDrag(this, axis, ticker, clock);
    }

    /**
     * Where a limit reached and the reason for a refused drag are said, and the key «Avanzar al próximo evento» has
     * now, which one of them names.
     */
    void setNotices(Consumer<String> newNotices, Supplier<Optional<KeyStroke>> newAdvanceKey) {
        notices = Objects.requireNonNull(newNotices, "newNotices");
        advanceKey = Objects.requireNonNull(newAdvanceKey, "newAdvanceKey");
    }

    NowDrag drag() {
        return drag;
    }

    /**
     * Looks at the simulation after a drag, at each step of the panel's timer: the line goes back to the displayed
     * waveforms once they are those of the last instant asked for, and the view is let go once the simulation is
     * somewhere else, or runs, forward or backward.
     */
    void look() {
        if (landing.isEmpty() || !landing.get().isDone()) {
            return;
        }
        long landed = landing.get().join().time();
        if (moves() || openDocument.latestSnapshot().time() != landed) {
            letGo();
        } else if (place.isPresent() && displayed.get().time() == landed) {
            place = Optional.empty();
            changed.run();
        }
    }

    /** «Seguir» follows again: pressed, or the simulation moved in another way than by dragging it. */
    void letGo() {
        landing = Optional.empty();
        place = Optional.empty();
        axis.release();
    }

    private boolean moves() {
        return openDocument.latestSnapshot().running() || openDocument.playingBackward();
    }

    private HistorySummary history() {
        return openDocument.latestHistory();
    }

    // --- what the drag asks and tells --------------------------------------------------------------------------

    @Override
    public Optional<String> reasonAgainst() {
        return StepReasons.ofTravel(history());
    }

    @Override
    public long now() {
        return place.orElseGet(() -> displayed.get().time());
    }

    @Override
    public long oldest() {
        return history().oldest().map(Position::time).orElseGet(this::now);
    }

    @Override
    public long newest() {
        return history().head().map(Position::time).orElseGet(this::now);
    }

    @Override
    public NowDrag.Interruption interruption() {
        if (moves()) {
            return seenAtRest ? NowDrag.Interruption.MOVED : NowDrag.Interruption.NONE;
        }
        seenAtRest = true;
        if (!history().enabled() || clearings() > clearingsBefore) {
            return NowDrag.Interruption.HISTORY_GONE;
        }
        return steps() > stepsBefore ? NowDrag.Interruption.MOVED : NowDrag.Interruption.NONE;
    }

    /** The last step that moved the time: an input given at one instant (a paused click) is not one. */
    private long steps() {
        return openDocument.latestStep().filter(step -> step.result().time() != step.result().fromTime())
                .map(StepReport::sequence).orElse(0L);
    }

    /** The last time the history was cleared; discarding its later part only brings the newest instant closer. */
    private long clearings() {
        return openDocument.latestHistoryNotice().filter(notice -> !notice.futureDiscarded())
                .map(HistoryNotice::sequence).orElse(0L);
    }

    @Override
    public void started() {
        begin(true);
    }

    private void begin(boolean cursorMayGoAlong) {
        place = Optional.of(now());
        landing = Optional.empty();
        axis.hold();
        cursorGoesAlong = cursorMayGoAlong && axis.cursor().isPresent() && axis.cursor().getAsLong() == now();
        seenAtRest = !moves();
        stepsBefore = steps();
        clearingsBefore = clearings();
    }

    /**
     * Why the simulation cannot be taken to {@code time} (the right-click menu): the history off, before the oldest
     * saved instant, or after the newest simulated one. Empty when it can.
     */
    Optional<String> reasonAgainstJumpTo(long time) {
        return reasonAgainst()
                .or(() -> history().oldest().filter(oldest -> time < oldest.time())
                        .map(oldest -> Messages.text("waveform.now.goHere.before")))
                .or(() -> history().head().filter(head -> time > head.time())
                        .map(head -> Messages.text("waveform.now.goHere.after")));
    }

    /**
     * A drag that ended at {@code time}: it pauses, the line is there at once, the view stays held, and the cursor does
     * not move, not even from now.
     */
    void jumpTo(long time) {
        begin(false);
        goTo(time);
        ended(NowDrag.Interruption.NONE);
    }

    @Override
    public void refused(String reason) {
        notices.accept(reason);
    }

    @Override
    public void limitReached(NowDrag.Limit limit) {
        notices.accept(switch (limit) {
            case OLDEST -> Messages.text("history.reason.oldest");
            case NEWEST -> newestReached();
        });
    }

    /** «Hasta aquí se ha simulado. Avanza con F7 o ▶», with the key the user gave that action. */
    private String newestReached() {
        return advanceKey.get().map(KeyNames::describe)
                .map(key -> Messages.text("waveform.now.newest").replace("{" + ADVANCE_ID + "}", key))
                .orElseGet(() -> Messages.text("waveform.now.newest.noKey"));
    }

    @Override
    public void goTo(long time) {
        place = Optional.of(time);
        if (cursorGoesAlong) {
            axis.setCursor(time);
        }
        openDocument.goToTime(time);
        changed.run();
    }

    @Override
    public void viewMoved() {
        changed.run();
    }

    @Override
    public void ended(NowDrag.Interruption why) {
        openDocument.endTravel();
        if (why == NowDrag.Interruption.MOVED) {
            letGo();
        } else {
            landing = Optional.of(openDocument.simulationPublished());
        }
        changed.run();
    }
}
