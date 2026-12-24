package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.SharingBehaviorState;
import cl.almejo.vsim.core.component.VisibleState.MemoryAccess;
import cl.almejo.vsim.core.memory.MemoryPages;
import cl.almejo.vsim.core.value.Value;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedSet;

/**
 * A RAM's or a ROM's state at one instant, for «volver atrás» (spec 2026-12-14-volver-atras-design §4.2, §4.7): the
 * words as a photo sharing the pages nothing wrote, the undefined bits, the access counters, the statistics the part
 * shows and what its reads and writes keep between events (the shared-D generation included, saved with the queued
 * read it guards). Two states of one memory that nothing wrote in between share every page, so a backward delta costs
 * only the written pages ({@link #pagesDifferentFrom}).
 *
 * @param initial        the memory's initial words, the same object in every state of one memory: what the words'
 *                       cost is measured against, so a ROM's words cost nothing
 * @param words          the words now (their undefined bits as 0)
 * @param undefinedBits  for each address written with something undefined, the bits of its word that are (the whole
 *                       word, or whole bytes with «Escritura por bytes»)
 * @param counts         the reads and writes per word, for the memory map
 * @param statistics     the counts and last accesses the part shows
 * @param tracking       what reading and writing keep between events
 */
public record MemoryBehaviorState(MemoryPages initial, MemoryPages words, Map<Long, Long> undefinedBits,
                                  MemoryAccessLog.Counts counts, Statistics statistics, Tracking tracking)
        implements SharingBehaviorState {

    /** Rough cost of the fields every state has, whatever the memory holds. */
    private static final long FIXED_BYTES = 256;
    /** Rough cost of one boxed address and its bits in the map of undefined words. */
    private static final long UNDEFINED_WORD_BYTES = 32;

    /**
     * What the part shows of its accesses: reads and writes made in all, the time and address of the last of each (-1:
     * none), the bits of the word that last write wrote, and the last access of any kind with its address.
     */
    public record Statistics(long readCount, long latestReadTime, long latestReadAddress, long writeCount,
                             long lastWriteTime, long lastWriteAddress, long lastWrittenBits,
                             MemoryAccess lastAccess, long lastAddress) {
        public Statistics {
            Objects.requireNonNull(lastAccess, "lastAccess");
        }
    }

    /**
     * What reading and writing keep between events: the clock's last value (for the edge), whether CS was on, the
     * address of the last counted read, the last write «sin reloj» (address, bytes and word), what the outputs were
     * last told to show (empty before the first time) and the shared-D generation.
     */
    public record Tracking(Value clock, boolean enabled, long lastReadAddress, long lastLevelWriteAddress,
                           long lastLevelWrittenBits, Value lastLevelWrite, Optional<Value> requestedOutput,
                           long dataGeneration) {
        public Tracking {
            Objects.requireNonNull(clock, "clock");
            Objects.requireNonNull(lastLevelWrite, "lastLevelWrite");
            Objects.requireNonNull(requestedOutput, "requestedOutput");
        }
    }

    public MemoryBehaviorState {
        Objects.requireNonNull(initial, "initial");
        Objects.requireNonNull(words, "words");
        undefinedBits = Map.copyOf(undefinedBits);
        Objects.requireNonNull(counts, "counts");
        Objects.requireNonNull(statistics, "statistics");
        Objects.requireNonNull(tracking, "tracking");
    }

    /**
     * The pages (address / {@link MemoryPages#WORDS_PER_PAGE}) whose words differ between this state and {@code newer},
     * a later state of the same memory: what a backward delta has to keep of the words.
     */
    public SortedSet<Long> pagesDifferentFrom(MemoryBehaviorState newer) {
        return words.pagesDifferentFrom(newer.words);
    }

    /** The written pages (those not shared with the initial words), the counters and the undefined bits. */
    @Override
    public long estimatedBytes() {
        return FIXED_BYTES + words.estimatedBytesNotSharedWith(initial)
                + counts.estimatedBytesNotSharedWith(new MemoryAccessLog.Counts(MemoryPages.EMPTY, MemoryPages.EMPTY))
                + undefinedBits.size() * UNDEFINED_WORD_BYTES;
    }

    @Override
    public long estimatedBytesNotSharedWith(BehaviorState newer) {
        if (newer == this) {
            return 0;
        }
        if (!(newer instanceof MemoryBehaviorState later)) {
            return estimatedBytes();
        }
        long undefinedBytes = undefinedBits.equals(later.undefinedBits) ? 0
                : undefinedBits.size() * UNDEFINED_WORD_BYTES;
        return FIXED_BYTES + words.estimatedBytesNotSharedWith(later.words)
                + counts.estimatedBytesNotSharedWith(later.counts) + undefinedBytes;
    }
}
