package cl.almejo.vsim.core.simulation.history;

/**
 * The history settings a circuit keeps of its own instead of Preferencias' (Propiedades ▸ «Historia para volver
 * atrás»): the memory in MB and a photo every {@code eventsPerPhoto} events, inside the same bounds as the preferences
 * ({@link HistoryLimits}). A circuit without one follows the preferences.
 */
public record HistoryOverride(int megabytes, int eventsPerPhoto) {

    public HistoryOverride {
        if (megabytes < HistoryLimits.MINIMUM_MEGABYTES || megabytes > HistoryLimits.MAXIMUM_MEGABYTES) {
            throw new IllegalArgumentException("history megabytes out of range: " + megabytes);
        }
        if (eventsPerPhoto < HistoryLimits.MINIMUM_EVENTS_PER_PHOTO
                || eventsPerPhoto > HistoryLimits.MAXIMUM_EVENTS_PER_PHOTO) {
            throw new IllegalArgumentException("events per photo out of range: " + eventsPerPhoto);
        }
    }

    /** Any numbers (a file's), rounded and brought inside the bounds. */
    public static HistoryOverride clamped(double megabytes, double eventsPerPhoto) {
        return new HistoryOverride(
                (int) Math.max(HistoryLimits.MINIMUM_MEGABYTES,
                        Math.min(HistoryLimits.MAXIMUM_MEGABYTES, Math.round(megabytes))),
                (int) Math.max(HistoryLimits.MINIMUM_EVENTS_PER_PHOTO,
                        Math.min(HistoryLimits.MAXIMUM_EVENTS_PER_PHOTO, Math.round(eventsPerPhoto))));
    }

    /** What the history takes. */
    public HistoryLimits limits() {
        return new HistoryLimits(megabytes * HistoryLimits.BYTES_PER_MEGABYTE, eventsPerPhoto);
    }
}
