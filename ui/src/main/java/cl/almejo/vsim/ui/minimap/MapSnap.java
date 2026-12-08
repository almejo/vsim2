package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.canvas.FrameTicker;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * The short glide of the map (or its button) from where the user let it go to its new place: a drop near a corner
 * snaps into it, «Mover a ▸» moves it there. Only the top-left corner glides; the size is the new one at once, so the
 * cached picture is not built again for every frame. Frames come from a {@link FrameTicker} and read the clock, so
 * tests drive them by hand; with «Animaciones: No» there is no glide. EDT only.
 */
final class MapSnap {

    /** How long the glide lasts, as the mockup's snap. */
    static final long DURATION_MILLISECONDS = 220;

    private final FrameTicker ticker;
    private final LongSupplier clock;
    private final Runnable repaint;
    private final BooleanSupplier animationsOn;
    private Optional<Glide> glide = Optional.empty();

    private record Glide(Point from, long startedAt) {
    }

    /**
     * @param clock   milliseconds
     * @param repaint repaints the canvas the map is on, once per frame
     * @param animationsOn whether animations are on, read at each start
     */
    MapSnap(FrameTicker ticker, LongSupplier clock, Runnable repaint, BooleanSupplier animationsOn) {
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.repaint = Objects.requireNonNull(repaint, "repaint");
        this.animationsOn = Objects.requireNonNull(animationsOn, "animationsOn");
    }

    /** Starts gliding from top-left corner {@code from} toward wherever the map's place is now. */
    void start(Point from) {
        if (!animationsOn.getAsBoolean()) {
            stop();
            return;
        }
        glide = Optional.of(new Glide(new Point(from), clock.getAsLong()));
        ticker.start(this::frame);
    }

    /** Where the map is drawn now: {@code target} itself, or on its way there while gliding. */
    Rectangle at(Rectangle target) {
        if (glide.isEmpty()) {
            return target;
        }
        Point from = glide.get().from();
        double eased = eased(progress(glide.get()));
        return new Rectangle((int) Math.round(from.x + (target.x - from.x) * eased),
                (int) Math.round(from.y + (target.y - from.y) * eased), target.width, target.height);
    }

    /** Ends the glide where the map belongs (a new drag, the pane going away). */
    void stop() {
        if (glide.isPresent()) {
            glide = Optional.empty();
            ticker.stop();
        }
    }

    private void frame() {
        if (glide.isEmpty() || progress(glide.get()) >= 1) {
            glide = Optional.empty();
            ticker.stop();
        }
        repaint.run();
    }

    private double progress(Glide current) {
        return Math.min(1, (clock.getAsLong() - current.startedAt()) / (double) DURATION_MILLISECONDS);
    }

    /** Ease out: quick at first, settling softly into the corner. */
    private static double eased(double progress) {
        double remaining = 1 - progress;
        return 1 - remaining * remaining * remaining;
    }
}
