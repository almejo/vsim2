package cl.almejo.vsim.core.terminal;

import cl.almejo.vsim.core.memory.MemoryPages;
import cl.almejo.vsim.core.memory.MutableMemoryContents;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The last bytes a Terminal received, oldest dropped first, for the window's byte monitor, the sounds and «Guardar
 * salida». Readers remember the last sequence number they saw and ask for what came {@link #since(long)}. Simulation
 * thread only.
 *
 * <p>Every log has an {@link #epoch()}, a number no other log of the run has: a «Reiniciar» builds a new log (numbering
 * from 1 again, another epoch) while a rebuilt part {@linkplain #copy() copies} it (same epoch, numbering goes on), so
 * a reader tells one from the other by the epoch, never by guessing from the numbers. A log put back by «volver atrás»
 * ({@link #restoredFrom}) is another epoch too: its numbers go back.
 *
 * <p>The times and values are kept as sparse copy-on-write words addressed by sequence number, a page of 256 entries
 * dropped whole once it falls out of the ring, so the {@link SavedState} of a photo shares every full page with the
 * live log and with the next photo.
 */
public final class ByteLog {

    /** How many bytes the ring keeps (spec §16, decision 8). */
    public static final int CAPACITY = 10_000;
    /** The value logged for an undefined or high-impedance data byte (the screen shows {@code ?}). */
    public static final int UNDEFINED = -1;

    /** One received byte: its number (from 1), the simulation time it arrived and its value or {@link #UNDEFINED}. */
    public record Entry(long sequence, long time, int value) {

        /** Whether the data pins were not fully defined on that edge. */
        public boolean undefined() {
            return value == UNDEFINED;
        }
    }

    /** A log at one instant («volver atrás»): the entries kept, the last number and how many entries count. */
    record SavedState(MemoryPages times, MemoryPages values, long lastSequence, int count) {

        /** Rough bytes this state holds that {@code newer} does not share with it. */
        long estimatedBytesNotSharedWith(SavedState newer) {
            return times.estimatedBytesNotSharedWith(newer.times) + values.estimatedBytesNotSharedWith(newer.values);
        }
    }

    private static final AtomicLong NEXT_EPOCH = new AtomicLong(1);

    private final long epoch;
    /** The time each byte arrived, at its sequence number. */
    private MutableMemoryContents times = new MutableMemoryContents();
    /** Each byte's value or {@link #UNDEFINED}, at its sequence number. */
    private MutableMemoryContents values = new MutableMemoryContents();
    private long lastSequence;
    private int count;

    ByteLog() {
        this(NEXT_EPOCH.getAndIncrement());
    }

    private ByteLog(long epoch) {
        this.epoch = epoch;
    }

    /** Identifies this log among all of the run: changes when a Terminal restarts, never on a rebuilt part. */
    public long epoch() {
        return epoch;
    }

    /** Records a byte; the oldest one leaves when the ring is full. */
    void append(long time, int value) {
        lastSequence++;
        times.set(lastSequence, time);
        values.set(lastSequence, value);
        count = Math.min(count + 1, CAPACITY);
        dropThePageThatLeftTheRing();
    }

    /** When the oldest entry kept starts a page, the page before it is out of the ring: it goes whole. */
    private void dropThePageThatLeftTheRing() {
        long oldestKept = lastSequence - CAPACITY + 1;
        if (oldestKept >= MemoryPages.WORDS_PER_PAGE && oldestKept % MemoryPages.WORDS_PER_PAGE == 0) {
            times.fill(oldestKept - MemoryPages.WORDS_PER_PAGE, oldestKept - 1, 0);
            values.fill(oldestKept - MemoryPages.WORDS_PER_PAGE, oldestKept - 1, 0);
        }
    }

    /** The entries still kept whose sequence number is greater than {@code sequence}, oldest first. */
    public List<Entry> since(long sequence) {
        long first = Math.max(sequence + 1, lastSequence - count + 1);
        List<Entry> entries = new ArrayList<>((int) Math.max(0, lastSequence - first + 1));
        for (long current = first; current <= lastSequence; current++) {
            entries.add(new Entry(current, times.word(current), (int) values.word(current)));
        }
        return entries;
    }

    /** The number of the last byte received; 0 before the first one. */
    public long lastSequence() {
        return lastSequence;
    }

    /** Forgets every entry; numbering goes on, so a reader's last sequence stays meaningful. */
    public void clear() {
        count = 0;
    }

    /** A separate log with the same entries and numbering. */
    ByteLog copy() {
        return withEntries(new ByteLog(epoch), saved());
    }

    /** The entries now, sharing the pages with this log until it writes them. */
    SavedState saved() {
        return new SavedState(times.frozenPages(), values.frozenPages(), lastSequence, count);
    }

    /** A log of a new epoch with the entries {@link #saved()} gave: its numbers may be behind what readers saw. */
    static ByteLog restoredFrom(SavedState state) {
        return withEntries(new ByteLog(), state);
    }

    private static ByteLog withEntries(ByteLog log, SavedState state) {
        log.times = new MutableMemoryContents(state.times());
        log.values = new MutableMemoryContents(state.values());
        log.lastSequence = state.lastSequence();
        log.count = state.count();
        return log;
    }
}
