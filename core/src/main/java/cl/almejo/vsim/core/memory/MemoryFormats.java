package cl.almejo.vsim.core.memory;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/** The list of memory file formats. */
public final class MemoryFormats {

    private static final List<MemoryFileFormat> ALL = List.of(new VsimMemoryFormat(), new LogisimRawFormat(),
            new BinaryMemoryFormat());

    private MemoryFormats() {
    }

    public static List<MemoryFileFormat> all() {
        return ALL;
    }

    /** The first format that says it can read a file with this name and first line. */
    public static Optional<MemoryFileFormat> forReading(String fileName, String firstLine) {
        return ALL.stream().filter(format -> format.canRead(fileName, firstLine)).findFirst();
    }

    /**
     * The format to read a file with these {@code bytes}. Automatic: binary when the content is not text (a NUL or
     * bytes that are not valid text), or when the extension is {@code .gb}, {@code .bin} or {@code .rom} and the text
     * does not announce a text format (a VSim header or Logisim's signature); else the text format that knows the name
     * or first line, VSim's by default. {@code TEXT} and {@code BINARY} force the group.
     */
    public static MemoryFileFormat forBytes(String fileName, byte[] bytes, MemoryFileEncoding encoding) {
        MemoryFileFormat binary = byId(BinaryMemoryFormat.ID);
        if (encoding == MemoryFileEncoding.BINARY) {
            return binary;
        }
        String firstLine = firstLine(bytes);
        Optional<MemoryFileFormat> text = ALL.stream().filter(format -> !format.binary())
                .filter(format -> format.canRead(fileName, firstLine)).findFirst();
        if (encoding == MemoryFileEncoding.TEXT) {
            return text.orElse(ALL.get(0));
        }
        if (!looksLikeText(bytes)) {
            return binary;
        }
        if (BinaryMemoryFormat.hasBinaryExtension(fileName)) {
            return ALL.stream().filter(format -> !format.binary())
                    .filter(format -> format.canRead("", firstLine)).findFirst().orElse(binary);
        }
        return text.orElse(ALL.get(0));
    }

    private static final int FIRST_LINE_BYTES = 512;

    private static String firstLine(byte[] bytes) {
        String start = new String(bytes, 0, Math.min(bytes.length, FIRST_LINE_BYTES), StandardCharsets.UTF_8);
        return start.lines().findFirst().orElse("");
    }

    /** Whether {@code bytes} are UTF-8 text with no NULs or other control characters (but tab, line ends, FF). */
    static boolean looksLikeText(byte[] bytes) {
        for (byte value : bytes) {
            if (value >= 0 && value < ' ' && value != '\t' && value != '\n' && value != '\r' && value != '\f') {
                return false;
            }
        }
        try {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException notText) {
            return false;
        }
    }

    public static MemoryFileFormat byId(String id) {
        return ALL.stream().filter(format -> format.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown memory format " + id));
    }
}
