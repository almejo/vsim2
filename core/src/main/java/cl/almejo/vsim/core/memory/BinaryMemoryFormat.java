package cl.almejo.vsim.core.memory;

import java.nio.ByteOrder;
import java.util.List;
import java.util.Locale;

/**
 * A ROM image as it is: the file's bytes from address 0, no header. It reads one byte per word; {@link #inWords} then
 * groups them for a memory of wider words. Reads only (a binary file is never written by VSim).
 */
public final class BinaryMemoryFormat implements MemoryFileFormat {

    public static final String ID = "binary";
    /** The longest file VSim reads, whatever the memory. */
    public static final int MAXIMUM_BYTES = VsimMemoryFormat.MAXIMUM_WORDS;
    private static final List<String> EXTENSIONS = List.of(".gb", ".bin", ".rom");
    private static final int BYTE_WIDTH = 8;
    private static final int BYTE_MASK = 0xFF;
    private static final int BYTES_PER_MEGABYTE = 1 << 20;

    @Override
    public String id() {
        return ID;
    }

    /** Known by extension only; whether a file's content is binary is {@link MemoryFormats#forBytes}'s to say. */
    @Override
    public boolean canRead(String fileName, String firstLine) {
        return hasBinaryExtension(fileName);
    }

    static boolean hasBinaryExtension(String fileName) {
        String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        return EXTENSIONS.stream().anyMatch(lowerName::endsWith);
    }

    @Override
    public boolean binary() {
        return true;
    }

    @Override
    public boolean canWrite() {
        return false;
    }

    @Override
    public List<String> extensions() {
        return EXTENSIONS;
    }

    @Override
    public MemoryFile read(String text) {
        throw new UnsupportedOperationException("the binary format reads bytes");
    }

    @Override
    public MemoryFile read(byte[] bytes) throws MemoryFileProblem {
        if (bytes.length > MAXIMUM_BYTES) {
            throw new MemoryFileProblem(1, "memory.file.binaryOverLimit",
                    List.of(bytes.length, MAXIMUM_BYTES / BYTES_PER_MEGABYTE));
        }
        MutableMemoryContents contents = new MutableMemoryContents();
        for (int address = 0; address < bytes.length; address++) {
            contents.set(address, bytes[address] & BYTE_MASK);
        }
        return new MemoryFile(MemoryHeader.empty(), contents.snapshot());
    }

    @Override
    public String write(MemoryFile file, int width) {
        throw new UnsupportedOperationException("the binary format is not written");
    }

    /**
     * Whether a file of {@code byteCount} bytes can go in a memory of {@code words} words of {@code width} bits: only
     * words of whole bytes, and never a cut.
     */
    public static void checkFits(int byteCount, long words, int width) throws MemoryFileProblem {
        if (width % BYTE_WIDTH != 0) {
            throw new MemoryFileProblem(1, "memory.file.binaryWidth", List.of(width));
        }
        if (byteCount > words * (width / BYTE_WIDTH)) {
            throw new MemoryFileProblem(1, "memory.file.binaryTooLarge", List.of(byteCount, words, width));
        }
    }

    /**
     * The first {@code byteCount} bytes of {@code bytes} (one per word, as this format reads them) grouped in words of
     * {@code width} bits, a multiple of 8. {@code order} says which byte of a word comes first in the file; the bytes
     * missing in the last word are 0.
     */
    public static MemoryContents inWords(MemoryContents bytes, int byteCount, int width, ByteOrder order) {
        int bytesPerWord = width / BYTE_WIDTH;
        if (bytesPerWord == 1) {
            return bytes;
        }
        MutableMemoryContents words = new MutableMemoryContents();
        for (int start = 0; start < byteCount; start += bytesPerWord) {
            long word = 0;
            for (int offset = 0; offset < bytesPerWord; offset++) {
                int place = order == ByteOrder.LITTLE_ENDIAN ? offset : bytesPerWord - 1 - offset;
                word |= bytes.word(start + offset) << place * BYTE_WIDTH;
            }
            words.set(start / bytesPerWord, word);
        }
        return words.snapshot();
    }
}
