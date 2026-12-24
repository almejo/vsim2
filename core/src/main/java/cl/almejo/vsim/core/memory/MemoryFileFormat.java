package cl.almejo.vsim.core.memory;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** One memory file format. Adding a format means writing one of these and listing it in {@link MemoryFormats}. */
public interface MemoryFileFormat {

    String id();

    /** Whether this format can read a file with this name and first line (used by import and by drag-and-drop). */
    boolean canRead(String fileName, String firstLine);

    boolean canWrite();

    MemoryFile read(String text) throws MemoryFileProblem;

    /**
     * The file's {@code bytes}: a text format reads them as strict UTF-8 text, the binary one as they are. A file that
     * is not text is refused with the key {@code memory.file.notText}.
     */
    default MemoryFile read(byte[] bytes) throws MemoryFileProblem {
        try {
            return read(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
        } catch (CharacterCodingException notText) {
            throw new MemoryFileProblem(1, "memory.file.notText", List.of());
        }
    }

    /** Whether this is a «Binario» format (bytes as they are) and not one of the «Texto» group. */
    default boolean binary() {
        return false;
    }

    /** The text of {@code file}; {@code width} is the memory's word width (it sets the digits written). */
    String write(MemoryFile file, int width);

    /** File name extensions (with the dot, lower case) this format is known by; may be empty. */
    List<String> extensions();
}
