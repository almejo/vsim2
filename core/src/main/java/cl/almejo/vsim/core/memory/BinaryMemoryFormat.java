package cl.almejo.vsim.core.memory;

import java.util.List;
import java.util.Locale;

/**
 * A ROM image as it is: the file's bytes from address 0, one byte per word, no header. Reads only (a binary file is
 * never written by VSim) and only into 8-bit-wide memories.
 */
public final class BinaryMemoryFormat implements MemoryFileFormat {

    public static final String ID = "binary";
    private static final List<String> EXTENSIONS = List.of(".gb", ".bin", ".rom");
    private static final int BYTE_WIDTH = 8;
    private static final int BYTE_MASK = 0xFF;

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
        if (bytes.length > VsimMemoryFormat.MAXIMUM_WORDS) {
            throw new MemoryFileProblem(1, "memory.file.binaryTooLarge",
                    List.of(bytes.length, (long) VsimMemoryFormat.MAXIMUM_WORDS));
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
     * 8-bit words, and never a cut.
     */
    public static void checkFits(int byteCount, long words, int width) throws MemoryFileProblem {
        if (width != BYTE_WIDTH) {
            throw new MemoryFileProblem(1, "memory.file.binaryWidth", List.of(width));
        }
        if (byteCount > words) {
            throw new MemoryFileProblem(1, "memory.file.binaryTooLarge", List.of(byteCount, words));
        }
    }
}
