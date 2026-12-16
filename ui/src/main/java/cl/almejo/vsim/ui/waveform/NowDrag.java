package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.ui.canvas.FrameTicker;

import java.util.Objects;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * The gesture that takes the line of now somewhere else («arrastrar las ondas»), from the press to the release, with
 * no window: it starts once the mouse moved {@link #START_PIXELS} (until then it is a click), puts now under the mouse
 * within the saved history, says each limit once per arrival, and near a side of the plot moves the view by itself,
 * the mouse still or not. Its ticker runs only while it drags: each frame also looks whether something else moved the
 * simulation or took its history, which ends it. EDT only.
 */
final class NowDrag {

    /** How far the mouse moves before a press is a drag and not a click (the spec's value, not scaled). */
    private static final double START_PIXELS = 4;
    static final int FRAME_MILLISECONDS = 16;
    /** Within this distance of a side of the plot, or past it, the view moves by itself. */
    private static final int SIDE_MARGIN = 24;
    /** From this distance on into the margin the view does not go faster. */
    private static final int FASTEST_AT = 60;
    /** Pixels the view moves in a millisecond for each pixel into the margin. */
    private static final double SIDE_SPEED = 0.012;
    /** A late frame moves the view as one this long, so a pause of the machine is not a leap. */
    private static final long LONGEST_FRAME_MILLISECONDS = 60;
    /** How far past a limit of the history the view goes by itself, so its edge is seen. */
    private static final int BEYOND_THE_LIMIT = 30;

    /** An end of what the simulation can be taken to. */
    enum Limit { OLDEST, NEWEST }

    /**
     * Why a drag cannot go on: something else moved the simulation ({@code MOVED}), or the history it goes through
     * went ({@code HISTORY_GONE}); {@code NONE} when the stage sees nothing of the kind.
     */
    enum Interruption { NONE, MOVED, HISTORY_GONE }

    /** What {@link Stage#ended} is told when nobody interrupted: the user let go, or cancelled. */
    static final Interruption LET_GO = Interruption.NONE;

    /** What the gesture moves and who shows it: the simulation and the panel, or a test's list. */
    interface Stage {

        /** Why now cannot be dragged (the history off), or empty. */
        Optional<String> reasonAgainst();

        /** Where the line is. */
        long now();

        /** The oldest instant the history keeps. */
        long oldest();

        /** The newest instant simulated. */
        long newest();

        /** What happened since {@link #started()} that ends the drag. */
        Interruption interruption();

        /** The mouse moved enough: a drag begins. */
        void started();

        /** A drag was tried with a {@link #reasonAgainst()}. */
        void refused(String reason);

        /** The mouse went past {@code limit} of what the history can reach, once per arrival: the stage says so. */
        void limitReached(Limit limit);

        /** The line goes to {@code time}, and the simulation as soon as it can. */
        void goTo(long time);

        /** The view moved by itself under the mouse. */
        void viewMoved();

        /** The drag ended and its ticker stopped: the user let go ({@link NowDrag#LET_GO}) or it was interrupted. */
        void ended(Interruption why);
    }

    /** {@code SPENT}: refused, cancelled, interrupted or the mouse lost, the button still down: the rest is ignored. */
    private enum Phase { IDLE, PRESSED, DRAGGING, SPENT }

    private final Stage stage;
    private final TimeAxis axis;
    private final FrameTicker ticker;
    private final LongSupplier clock;
    private Phase phase = Phase.IDLE;
    private double pressedAt;
    private double pointer;
    /** Whether the mouse was out of the margin it was pressed in, if any, at some moment of this drag. */
    private boolean leftThePressedMargin;
    private long begin;
    private long lastFrame;
    /** The limit the mouse is past now, said already. */
    private Optional<Limit> past = Optional.empty();

    /** @param clock what the frames of {@code ticker} read, in milliseconds */
    NowDrag(Stage stage, TimeAxis axis, FrameTicker ticker, LongSupplier clock) {
        this.stage = Objects.requireNonNull(stage, "stage");
        this.axis = Objects.requireNonNull(axis, "axis");
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** The button went down on the line of now or its handle, {@code x} pixels from the left of the plot. */
    void press(double x) {
        stop();
        phase = Phase.PRESSED;
        pressedAt = x;
    }

    /** The mouse moved to {@code x} with the button down; it may be out of the plot. */
    void move(double x) {
        if (phase == Phase.PRESSED && Math.abs(x - pressedAt) >= START_PIXELS) {
            start(x);
        } else if (phase == Phase.DRAGGING && !endIfInterrupted()) {
            pointTo(x);
            follow();
        }
    }

    /** The button went up: whether it was a click, since the mouse did not move enough. */
    boolean release() {
        boolean click = phase == Phase.PRESSED;
        stop();
        return click;
    }

    /** Esc: the simulation goes back to where the drag found it, and the rest of the gesture does nothing. */
    void cancel() {
        if (phase == Phase.DRAGGING) {
            stage.goTo(begin);
            end(LET_GO, Phase.SPENT);
        }
    }

    /** The rest of the mouse may never come (the focus went): a drag ends where it is, the button still down. */
    void loseTheMouse() {
        if (phase == Phase.DRAGGING) {
            end(LET_GO, Phase.SPENT);
        }
    }

    /** The button is up, or the panel went away: a drag ends where it is, and nothing is waited for any more. */
    void stop() {
        if (phase == Phase.DRAGGING) {
            end(LET_GO, Phase.IDLE);
        }
        phase = Phase.IDLE;
    }

    boolean isDragging() {
        return phase == Phase.DRAGGING;
    }

    /** Whether the button that pressed now is still down, as far as is known. */
    boolean isPressed() {
        return phase != Phase.IDLE;
    }

    private void start(double x) {
        Optional<String> reason = stage.reasonAgainst();
        if (reason.isPresent()) {
            phase = Phase.SPENT;
            stage.refused(reason.get());
            return;
        }
        phase = Phase.DRAGGING;
        begin = stage.now();
        leftThePressedMargin = false;
        pointTo(x);
        past = Optional.empty();
        lastFrame = clock.getAsLong();
        stage.started();
        sayALimitJustPassed();
        stage.goTo(placeUnderTheMouse()); // even where it is already: it pauses
        ticker.start(this::frame);
    }

    private void pointTo(double x) {
        pointer = x;
        if (intoAMargin(x) == 0 || Math.signum(intoAMargin(x)) != Math.signum(intoAMargin(pressedAt))) {
            leftThePressedMargin = true;
        }
    }

    /** How many pixels {@code x} is into the margin of a side, or past it: negative at the left, 0 in neither. */
    private double intoAMargin(double x) {
        int margin = WaveformPainter.scaled(SIDE_MARGIN);
        return x < margin ? x - margin : Math.max(0, x - (axis.width() - margin));
    }

    /**
     * As {@link #intoAMargin} for the mouse, but 0 while it has not left the margin it was pressed in nor gone further
     * to that side: now is usually at the right edge, and a slow start from there goes back, not on.
     */
    private double intoTheSideItGoesTo() {
        double into = intoAMargin(pointer);
        boolean furtherOut = Math.signum(into) * (pointer - pressedAt) > 0;
        return leftThePressedMargin || furtherOut ? into : 0;
    }

    private void end(Interruption why, Phase next) {
        ticker.stop();
        phase = next;
        stage.ended(why);
    }

    /** Ends the drag when the stage says something interrupted it; whether it did. */
    private boolean endIfInterrupted() {
        Interruption why = stage.interruption();
        if (why == Interruption.NONE) {
            return false;
        }
        end(why, Phase.SPENT);
        return true;
    }

    /** A frame of the ticker, which starts with the drag and stops in {@link #end}: no frame comes after it. */
    private void frame() {
        if (endIfInterrupted()) {
            return;
        }
        long now = clock.getAsLong();
        long elapsed = Math.clamp(now - lastFrame, 0, LONGEST_FRAME_MILLISECONDS);
        lastFrame = now;
        double speed = sideSpeed();
        if (speed != 0 && elapsed > 0) {
            axis.slideBy(speed * elapsed);
            stage.viewMoved();
            follow();
        } else if (past.isPresent() || stage.now() < stage.oldest() || stage.now() > stage.newest()) {
            follow(); // the limits are not where they were
        }
    }

    private void follow() {
        sayALimitJustPassed();
        long place = placeUnderTheMouse();
        if (place != stage.now()) {
            stage.goTo(place);
        }
    }

    /** The time under the mouse, within the plot: the history may not reach it. */
    private long timeUnderTheMouse() {
        return Math.round(axis.timeAt(Math.clamp(pointer, 0, (double) axis.width())));
    }

    /** {@link #timeUnderTheMouse}, within the saved history. */
    private long placeUnderTheMouse() {
        return Math.clamp(timeUnderTheMouse(), stage.oldest(), Math.max(stage.oldest(), stage.newest()));
    }

    private Optional<Limit> limitUnderTheMouse() {
        long time = timeUnderTheMouse();
        if (time < stage.oldest()) {
            return Optional.of(Limit.OLDEST);
        }
        return time > stage.newest() ? Optional.of(Limit.NEWEST) : Optional.empty();
    }

    private void sayALimitJustPassed() {
        Optional<Limit> limit = limitUnderTheMouse();
        if (!limit.equals(past)) {
            past = limit;
            limit.ifPresent(stage::limitReached);
        }
    }

    /**
     * Pixels the view moves by itself in a millisecond, towards later times (negative: earlier), with the mouse near a
     * side or past it; 0 away from the sides and once the limit of that side is in sight.
     */
    private double sideSpeed() {
        double into = intoTheSideItGoesTo();
        double beyond = WaveformPainter.scaled(BEYOND_THE_LIMIT);
        boolean somewhereToGo = into < 0 ? axis.xOf(stage.oldest()) < beyond
                : into > 0 && axis.xOf(stage.newest()) > axis.width() - beyond;
        int fastest = WaveformPainter.scaled(FASTEST_AT);
        return somewhereToGo ? Math.clamp(into, -fastest, fastest) * SIDE_SPEED : 0;
    }
}
