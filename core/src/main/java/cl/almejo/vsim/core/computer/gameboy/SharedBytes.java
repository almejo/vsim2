package cl.almejo.vsim.core.computer.gameboy;

import java.util.Arrays;
import java.util.BitSet;

/**
 * A block of bytes kept in pages that are copied on write (the video's 8 KB VRAM and its OAM): {@link #share} hands out
 * a {@link Photo} that never changes and copies no page; the next write copies only its own page. So «volver atrás»
 * can take a photo every cycle without copying 8 KB each time (plan, review focus 4). Belongs to one thread.
 */
public final class SharedBytes {

    private final int size;
    private final int pageSize;
    private final byte[][] pages;
    /** The pages no photo has: only those are written in place. */
    private final BitSet own = new BitSet();
    /** The bytes copied since the last photo, so the next one knows what it does not share. */
    private long copiedSinceLastPhoto;
    /** The photo of the bytes as they are now; null once something was written after it. */
    private Photo shared;

    /** {@code size} bytes at 0 in pages of {@code pageSize}. */
    SharedBytes(int size, int pageSize) {
        if (size < 1 || pageSize < 1) {
            throw new IllegalArgumentException("not a block of bytes: " + size + " in pages of " + pageSize);
        }
        this.size = size;
        this.pageSize = pageSize;
        this.pages = new byte[Math.ceilDiv(size, pageSize)][];
        for (int page = 0; page < pages.length; page++) {
            pages[page] = new byte[Math.min(pageSize, size - page * pageSize)];
            own.set(page);
        }
    }

    int get(int index) {
        return pages[index / pageSize][index % pageSize] & Photo.BYTE_MASK;
    }

    /** Writes one byte; writing what is there already copies nothing. */
    void set(int index, int value) {
        int page = index / pageSize;
        byte written = (byte) value;
        if (pages[page][index % pageSize] == written) {
            return;
        }
        if (!own.get(page)) {
            pages[page] = pages[page].clone();
            own.set(page);
            copiedSinceLastPhoto += pages[page].length;
        }
        pages[page][index % pageSize] = written;
        shared = null;
    }

    /** Every byte at 0 again. */
    void clear() {
        for (int index = 0; index < size; index++) {
            set(index, 0);
        }
    }

    /** The bytes as they are now, which never change: the same object while nothing is written. */
    Photo share() {
        if (shared == null) {
            shared = new Photo(pages.clone(), pageSize, copiedSinceLastPhoto);
            own.clear();
            copiedSinceLastPhoto = 0;
        }
        return shared;
    }

    /** Goes back to {@code photo}, one of this size, sharing its pages. */
    void restore(Photo photo) {
        if (photo.size() != size || photo.pageSize != pageSize) {
            throw new IllegalArgumentException("a photo of another size");
        }
        System.arraycopy(photo.pages, 0, pages, 0, pages.length);
        own.clear();
        copiedSinceLastPhoto = 0;
        shared = photo;
    }

    /**
     * The bytes at one instant; never changes. Equal by its bytes. {@link #freshBytes} is what it does not share with
     * the photo before it of the same block, for the history's memory limit.
     */
    public static final class Photo {

        static final int BYTE_MASK = 0xFF;

        private final byte[][] pages;
        private final int pageSize;
        private final long freshBytes;

        private Photo(byte[][] pages, int pageSize, long freshBytes) {
            this.pages = pages;
            this.pageSize = pageSize;
            this.freshBytes = freshBytes;
        }

        /** The byte at {@code index}, 0–255. */
        public int get(int index) {
            return pages[index / pageSize][index % pageSize] & BYTE_MASK;
        }

        public int size() {
            int last = pages.length - 1;
            return last * pageSize + pages[last].length;
        }

        /** Rough bytes this photo holds that the one before it does not. */
        public long freshBytes() {
            return freshBytes;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Photo photo && Arrays.deepEquals(pages, photo.pages);
        }

        @Override
        public int hashCode() {
            return Arrays.deepHashCode(pages);
        }
    }
}
