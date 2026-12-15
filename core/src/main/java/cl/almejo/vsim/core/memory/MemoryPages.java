package cl.almejo.vsim.core.memory;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A photo of sparse words for «volver atrás» (spec 2026-12-14-volver-atras-design §4.7): the pages of a
 * {@link MutableMemoryContents} at one instant, shared by reference, never written again. Unlike
 * {@link MemoryContents} it computes nothing when it is taken (no count, no highest address), so a photo of a big
 * memory costs one map copy and nothing per word, and two photos tell which pages differ by page identity.
 */
public final class MemoryPages implements SparseWords {

    /** How many words one page holds. */
    public static final int WORDS_PER_PAGE = MemoryContents.PAGE_SIZE;
    /** What one page costs: its words, as {@code long}s. */
    public static final long PAGE_BYTES = (long) WORDS_PER_PAGE * Long.BYTES;
    /** No word set. */
    public static final MemoryPages EMPTY = new MemoryPages(new TreeMap<>());
    /** Rough cost of a page's place in the map (entry, key, array header), counted with the page. */
    private static final long ENTRY_BYTES = 64;

    /** Pages by page index; never mutated, never holds an all-zero page. */
    private final SortedMap<Long, long[]> pages;

    /** Takes ownership of {@code pages}; their arrays are never written again (see {@link MutableMemoryContents}). */
    MemoryPages(SortedMap<Long, long[]> pages) {
        this.pages = Collections.unmodifiableSortedMap(pages);
    }

    /** The pages of {@code contents}, shared (a memory's initial words: a ROM's photos then cost nothing for them). */
    public static MemoryPages of(MemoryContents contents) {
        return new MemoryPages(contents.sharedPages());
    }

    @Override
    public long word(long address) {
        long[] page = pages.get(address >>> MemoryContents.PAGE_BITS);
        return page == null ? 0 : page[(int) (address & (MemoryContents.PAGE_SIZE - 1))];
    }

    @Override
    public boolean pageHolds(long address) {
        return pages.containsKey(address >>> MemoryContents.PAGE_BITS);
    }

    /** How many pages hold a non-zero word. */
    public int pageCount() {
        return pages.size();
    }

    /**
     * The indexes (address / {@link #WORDS_PER_PAGE}) of the pages whose words differ between this photo and
     * {@code other}, ascending: a page only one of them has, or one both have with other words. A page both share by
     * reference is never compared word by word, so photos of a big memory with a few written pages compare fast.
     */
    public SortedSet<Long> pagesDifferentFrom(MemoryPages other) {
        SortedSet<Long> different = new TreeSet<>();
        if (other == this) {
            return different;
        }
        for (Map.Entry<Long, long[]> entry : pages.entrySet()) {
            long[] page = other.pages.get(entry.getKey());
            if (page != entry.getValue() && !Arrays.equals(page, entry.getValue())) {
                different.add(entry.getKey());
            }
        }
        for (Long pageIndex : other.pages.keySet()) {
            if (!pages.containsKey(pageIndex)) {
                different.add(pageIndex);
            }
        }
        return different;
    }

    /**
     * Rough bytes this photo holds that {@code other} does not share with it: a full page and its map entry for each
     * page that is not the same array in {@code other} (the map of shared pages is not counted).
     */
    public long estimatedBytesNotSharedWith(MemoryPages other) {
        if (other == this) {
            return 0;
        }
        long bytes = 0;
        for (Map.Entry<Long, long[]> entry : pages.entrySet()) {
            if (other.pages.get(entry.getKey()) != entry.getValue()) {
                bytes += PAGE_BYTES + ENTRY_BYTES;
            }
        }
        return bytes;
    }

    /** {@link #estimatedBytesNotSharedWith} plus this photo's own map, for many photos a few accesses apart. */
    public long estimatedBytesWithItsMapNotSharedWith(MemoryPages other) {
        return other == this ? 0 : estimatedBytesNotSharedWith(other) + ENTRY_BYTES * pages.size();
    }

    /** A new map with the same page arrays, for a {@link MutableMemoryContents} that starts from this photo. */
    TreeMap<Long, long[]> sharedCopy() {
        return new TreeMap<>(pages);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MemoryPages that && pages.size() == that.pages.size()
                && pagesDifferentFrom(that).isEmpty();
    }

    @Override
    public int hashCode() {
        return hashOf(pages);
    }

    /** A hash of pages by their words, the same for {@link MemoryContents} and photos holding the same words. */
    static int hashOf(Map<Long, long[]> pages) {
        int hash = 17;
        for (Map.Entry<Long, long[]> entry : pages.entrySet()) {
            hash = 31 * hash + entry.getKey().hashCode();
            hash = 31 * hash + Arrays.hashCode(entry.getValue());
        }
        return hash;
    }

    @Override
    public String toString() {
        return "MemoryPages[" + pages.size() + " pages]";
    }
}
