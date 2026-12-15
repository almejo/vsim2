package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.value.Value;

import java.util.Objects;

/**
 * The drive state of one pin at one instant, for «volver atrás»
 * ({@link cl.almejo.vsim.core.simulation.history.EngineState}): what it drives and last saw, and its drives in flight.
 * Opaque outside the engine. The drive in flight is the same event object as in the saved queue
 * ({@link SchedulerState}) and is kept only while the pin has drives in flight, so a snapshot never holds an event that
 * already ran. Two snapshots are equal when their values and counts are, whatever event object brings the drive in
 * flight (a run simulated again makes new ones); as with {@link SchedulerState}, restore a snapshot only together with
 * the queue saved with it.
 */
public final class PinSnapshot {

    /** Rough bytes one snapshot holds (the object and its reference; the {@link Value}s are shared). */
    public static final long ESTIMATED_BYTES = 56;

    private final Value driven;
    private final Value lastSeen;
    private final int pendingDrives;
    private final Value headingTo;
    private final long headingToTime;
    private final boolean changedCourse;
    /** The pin's drive in flight that brings {@code headingTo}; null when it has none in flight. */
    private final ComponentInstance.DriveEvent latestDrive;

    private PinSnapshot(PinState pin) {
        this.driven = pin.driven;
        this.lastSeen = pin.lastSeen;
        this.pendingDrives = pin.pendingDrives;
        this.headingTo = pin.headingTo;
        this.headingToTime = pin.headingToTime;
        this.changedCourse = pin.changedCourse;
        this.latestDrive = pin.pendingDrives > 0 ? pin.latestDrive : null;
    }

    /**
     * The snapshot of {@code pin} now: the one taken last time while the pin did not change since (immutable, so photos
     * share it and a backward delta keeps only the pins that changed; review of T9), else a new one.
     */
    static PinSnapshot of(PinState pin) {
        PinSnapshot saved = pin.savedSnapshot;
        if (saved == null || !saved.describes(pin)) {
            saved = new PinSnapshot(pin);
            pin.savedSnapshot = saved;
        }
        return saved;
    }

    /** Whether this snapshot puts back exactly what {@code pin} holds now (the drive in flight the very same event). */
    private boolean describes(PinState pin) {
        return pendingDrives == pin.pendingDrives
                && latestDrive == (pin.pendingDrives > 0 ? pin.latestDrive : null)
                && headingToTime == pin.headingToTime
                && changedCourse == pin.changedCourse
                && driven.equals(pin.driven)
                && lastSeen.equals(pin.lastSeen)
                && headingTo.equals(pin.headingTo);
    }

    /** Puts this state back on {@code pin}, the same pin it was taken from. */
    void restoreInto(PinState pin) {
        pin.driven = driven;
        pin.lastSeen = lastSeen;
        pin.pendingDrives = pendingDrives;
        pin.headingTo = headingTo;
        pin.headingToTime = headingToTime;
        pin.changedCourse = changedCourse;
        pin.latestDrive = latestDrive;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PinSnapshot pin
                && driven.equals(pin.driven)
                && lastSeen.equals(pin.lastSeen)
                && pendingDrives == pin.pendingDrives
                && headingTo.equals(pin.headingTo)
                && headingToTime == pin.headingToTime
                && changedCourse == pin.changedCourse
                && (latestDrive == null) == (pin.latestDrive == null);
    }

    @Override
    public int hashCode() {
        return Objects.hash(driven, lastSeen, pendingDrives, headingTo, headingToTime, changedCourse);
    }
}
