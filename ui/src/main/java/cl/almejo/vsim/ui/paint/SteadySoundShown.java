package cl.almejo.vsim.ui.paint;

import java.util.OptionalDouble;
import java.util.function.LongSupplier;

/**
 * What the faces of the «Sonido Game Boy» say about «Sonido continuo»: the steady share of real speed the circuit on
 * screen sounds at, whether the user set it aside by picking a speed by hand, and, for a few seconds after the share
 * went down, the one it came from. Only the circuit on screen plays, so there is one; the hearing of that circuit
 * writes it on the EDT and the faces read it when they paint.
 */
public final class SteadySoundShown {

    /** How long a face says the share went down, in nanoseconds. */
    static final long DROP_SHOWN_NANOS = 5_000_000_000L;

    private static volatile Shown shown = new Shown(OptionalDouble.empty(), false, 0, Long.MIN_VALUE);
    private static volatile LongSupplier clock = System::nanoTime;

    /** The state the faces read: {@code droppedFrom} is the share before the last fall, at {@code droppedAt}. */
    record Shown(OptionalDouble share, boolean setAside, double droppedFrom, long droppedAt) {
    }

    private SteadySoundShown() {
    }

    /** The share sounding now (empty while it is found or off) and whether it is set aside by a hand-picked speed. */
    public static void show(OptionalDouble share, boolean setAside) {
        Shown before = shown;
        double droppedFrom = before.droppedFrom();
        long droppedAt = before.droppedAt();
        if (share.isPresent() && before.share().isPresent()
                && share.getAsDouble() < before.share().getAsDouble()) {
            droppedFrom = before.share().getAsDouble();
            droppedAt = clock.getAsLong();
        }
        shown = new Shown(share, setAside, droppedFrom, droppedAt);
    }

    /** Nothing sounds continuous: the circuit on screen has no sound to stretch. */
    public static void clear() {
        shown = new Shown(OptionalDouble.empty(), false, 0, Long.MIN_VALUE);
    }

    static Shown shown() {
        return shown;
    }

    /** The share the faces say it came down from, while that is recent. */
    static OptionalDouble recentDrop() {
        Shown now = shown;
        boolean recent = now.droppedAt() != Long.MIN_VALUE && clock.getAsLong() - now.droppedAt() < DROP_SHOWN_NANOS;
        return recent && now.share().isPresent() ? OptionalDouble.of(now.droppedFrom()) : OptionalDouble.empty();
    }

    /** For tests: the clock the drop's time is read from. */
    static void useClock(LongSupplier testClock) {
        clock = testClock;
    }
}
