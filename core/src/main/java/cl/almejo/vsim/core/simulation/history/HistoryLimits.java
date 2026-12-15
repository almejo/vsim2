package cl.almejo.vsim.core.simulation.history;

/**
 * How much a history keeps and how often it photographs the engine (spec 2026-12-14-volver-atras-design §2, §4.7):
 * about {@code bytes} at most, and a photo every {@code eventsPerPhoto} events. Fewer events per photo make a
 * «retroceder» faster (less to re-simulate) but cost memory and forward speed; more do the opposite.
 */
public record HistoryLimits(long bytes, int eventsPerPhoto) {

    /**
     * Events between two photos unless the user chose otherwise (Preferencias ▸ Simulación). Measured (fix round 3,
     * 2026-12-15): at 100 000 a rewind of the generated 4 500-part circuit takes about 45 ms (median; at most 80–130
     * ms) and one of the user's CPU about 20 ms, while the forward run slows only about 1.07x (1.2x at 10 000) and
     * 64 MB holds far more of the run.
     */
    public static final int DEFAULT_EVENTS_PER_PHOTO = 100_000;

    /** The memory a history may keep unless the user chose otherwise, in MB (the one source of the bounds: here). */
    public static final int DEFAULT_MEGABYTES = 64;
    public static final int MINIMUM_MEGABYTES = 8;
    public static final int MAXIMUM_MEGABYTES = 1_024;
    /** Photos at least this far apart: closer ones would slow the simulation and fill the memory for little gain. */
    public static final int MINIMUM_EVENTS_PER_PHOTO = 1_000;
    /** Photos at most this far apart: a «retroceder» re-simulates up to this many events. */
    public static final int MAXIMUM_EVENTS_PER_PHOTO = 1_000_000;
    public static final long BYTES_PER_MEGABYTE = 1024L * 1024;

    public HistoryLimits {
        if (bytes <= 0) {
            throw new IllegalArgumentException("the history's limit must be positive: " + bytes);
        }
        if (eventsPerPhoto < 1) {
            throw new IllegalArgumentException("at least one event between photos: " + eventsPerPhoto);
        }
    }

    /** About {@code bytes} at most, with the default photo interval. */
    public static HistoryLimits of(long bytes) {
        return new HistoryLimits(bytes, DEFAULT_EVENTS_PER_PHOTO);
    }
}
