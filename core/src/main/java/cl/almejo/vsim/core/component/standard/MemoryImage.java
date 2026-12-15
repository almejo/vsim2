package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.memory.MemoryPages;
import cl.almejo.vsim.core.memory.SparseWords;

/**
 * What the memory map draws of a memory: its words and how many times each was read and written. Either the memory as
 * it is now, read without copying ({@link MemoryBehavior#liveImage()}: simulation thread only, good until something
 * runs), or a photo of it ({@link MemoryBehavior#photoImage()}: immutable, sharing the pages nothing touched), for the
 * instants of «Play hacia atrás».
 *
 * @param blockBits the words that share one counter, as a power of two
 */
public record MemoryImage(SparseWords words, SparseWords reads, SparseWords writes, int blockBits) {

    /** The word at {@code address} (an undefined one, or one past the last address, as 0). */
    public long word(long address) {
        return words.word(address);
    }

    /** How many words share one counter. */
    public long wordsPerCounter() {
        return 1L << blockBits;
    }

    /** See {@link MemoryAccessLog#readsPerCell}. */
    public long[] readsPerCell(long firstAddress, long wordsPerCell, int cells) {
        return perCell(reads, blockBits, firstAddress, wordsPerCell, cells);
    }

    /** See {@link MemoryAccessLog#writesPerCell}. */
    public long[] writesPerCell(long firstAddress, long wordsPerCell, int cells) {
        return perCell(writes, blockBits, firstAddress, wordsPerCell, cells);
    }

    static long[] perCell(SparseWords counters, int blockBits, long firstAddress, long wordsPerCell, int cells) {
        if (wordsPerCell < 1 || cells < 0 || firstAddress < 0) {
            throw new IllegalArgumentException("cells of " + wordsPerCell + " words, " + cells + " cells from "
                    + firstAddress);
        }
        long[] sums = new long[cells];
        for (int cell = 0; cell < cells; cell++) {
            long first = (firstAddress + cell * wordsPerCell) >>> blockBits;
            long last = (firstAddress + (cell + 1) * wordsPerCell - 1) >>> blockBits;
            long sum = 0;
            for (long counter = first; counter <= last; counter++) {
                if (!counters.pageHolds(counter)) {
                    counter |= MemoryPages.WORDS_PER_PAGE - 1; // skip the untouched page
                    continue;
                }
                sum += counters.word(counter);
            }
            sums[cell] = sum;
        }
        return sums;
    }

    /** Rough bytes this photo holds that {@code previous}, an earlier one of the same memory, does not share. */
    public long estimatedBytesNotSharedWith(MemoryImage previous) {
        return bytesNotShared(words, previous.words) + bytesNotShared(reads, previous.reads)
                + bytesNotShared(writes, previous.writes);
    }

    private static long bytesNotShared(SparseWords words, SparseWords previous) {
        return words instanceof MemoryPages pages && previous instanceof MemoryPages earlier
                ? pages.estimatedBytesWithItsMapNotSharedWith(earlier) : 0;
    }
}
