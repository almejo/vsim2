package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.simulation.HistoryNotice;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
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
import java.util.OptionalLong;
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

    /** The shortcut of «Avanzar al próximo evento»: its key goes into the notice of the newest instant. */
    static final String ADVANCE_ID = "simulation.advance";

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
    /**
     * The snapshot with the first instant a drag asked for; empty before asking. What was asked of the simulation
     * before the drag is served by then, and arriving forgets the last step: a run or a step seen later is somebody
     * else's doing.
     */
    private Optional<CompletableFuture<SimulationSnapshot>> firstLanding = Optional.empty();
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
        if (movedByOthers() || openDocument.latestSnapshot().time() != landed || landedElsewhere(landed)) {
            followAgain();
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

    /**
     * {@link #letGo} because the simulation moved in another way: the line walks from where it is to its place, and
     * the view goes with it from there; at once after «Reiniciar», which begins again somewhere else.
     */
    private void followAgain() {
        long line = now();
        letGo();
        if (!restarted()) {
            axis.releaseFrom(line);
        }
        axis.follow(displayed.get().time(), displayed.get().headTime());
        changed.run();
    }

    /** Whether the simulation, once at an instant of the drag, moved on in another way: a run, a step, «Reiniciar». */
    private boolean movedByOthers() {
        return openDocument.latestSnapshot().running() || openDocument.playingBackward() || stepped() || restarted();
    }

    /** Whether a step moved the time since the last arrival: an input given at one instant (a paused click) is none. */
    private boolean stepped() {
        return openDocument.latestStep().filter(step -> step.result().time() != step.result().fromTime()).isPresent();
    }

    private boolean restarted() {
        return openDocument.latestHistoryNotice().filter(notice -> notice.sequence() > clearingsBefore)
                .flatMap(HistoryNotice::clearReason).filter(HistoryClearReason.RESTART::equals).isPresent();
    }

    /**
     * Whether something served together with the last instant asked for took the simulation away from it. A history
     * just cut or begun again limits where that instant is: arriving at its end is arriving.
     */
    private boolean landedElsewhere(long landed) {
        return oldestSaved().isPresent()
                && place.filter(line -> Math.clamp(line, oldest(), Math.max(oldest(), newest())) != landed).isPresent();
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

    /** The oldest instant the history keeps; empty with none. */
    OptionalLong oldestSaved() {
        return history().oldest().map(oldest -> OptionalLong.of(oldest.time())).orElseGet(OptionalLong::empty);
    }

    @Override
    public long oldest() {
        return oldestSaved().orElseGet(this::now);
    }

    @Override
    public long newest() {
        return history().head().map(Position::time).orElseGet(this::now);
    }

    @Override
    public NowDrag.Interruption interruption() {
        if (firstLanding.filter(CompletableFuture::isDone).isEmpty()) {
            return NowDrag.Interruption.NONE;
        }
        if (movedByOthers()) {
            return NowDrag.Interruption.MOVED;
        }
        return !history().enabled() || clearings() > clearingsBefore
                ? NowDrag.Interruption.HISTORY_GONE : NowDrag.Interruption.NONE;
    }

    /** The last time the history was cleared; discarding its later part only brings the newest instant closer. */
    private long clearings() {
        return openDocument.latestHistoryNotice().filter(notice -> !notice.futureDiscarded())
                .map(HistoryNotice::sequence).orElse(0L);
    }

    @Override
    public void started() {
        begin();
        cursorGoesAlong = axis.cursor().isPresent() && axis.cursor().getAsLong() == now();
    }

    /** The line stays where it is and the view is held; the cursor stays too unless the caller says otherwise. */
    private void begin() {
        place = Optional.of(now());
        landing = Optional.empty();
        firstLanding = Optional.empty();
        axis.hold();
        cursorGoesAlong = false;
        clearingsBefore = clearings();
    }

    /**
     * Why the simulation cannot be taken to {@code time} (the right-click menu): the history off, before the oldest
     * saved instant, or after the newest simulated one. Empty when it can.
     */
    Optional<String> reasonAgainstJumpTo(long time) {
        Optional<String> reason = reasonAgainst();
        if (reason.isPresent()) {
            return reason;
        }
        if (time < oldest()) {
            return Optional.of(Messages.text("waveform.now.goHere.before"));
        }
        return time > newest() ? Optional.of(Messages.text("waveform.now.goHere.after")) : Optional.empty();
    }

    /**
     * Where a right-click goes: the {@code snapped} time (the edge next to the click), but the {@code under} time (the
     * one exactly under the mouse) when only the edge is out of reach and the mouse is in it.
     */
    long timeToJumpTo(long snapped, long under) {
        boolean onlyTheEdgeIsOut = reasonAgainstJumpTo(snapped).isPresent() && reasonAgainstJumpTo(under).isEmpty();
        return onlyTheEdgeIsOut ? under : snapped;
    }

    /**
     * A drag that ended at {@code time}: it pauses, the line is there at once, the view stays held, and the cursor does
     * not move, not even from now.
     */
    void jumpTo(long time) {
        begin();
        goTo(time);
        ended(NowDrag.LET_GO);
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
        if (firstLanding.isEmpty()) {
            firstLanding = Optional.of(openDocument.simulationPublished());
        }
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
            followAgain();
        } else {
            landing = Optional.of(openDocument.simulationPublished());
            changed.run();
        }
    }
}
