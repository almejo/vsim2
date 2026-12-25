package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.memory.BinaryMemoryFormat;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.memory.MemoryFile;
import cl.almejo.vsim.core.memory.MemoryFileEncoding;
import cl.almejo.vsim.core.memory.MemoryFileFormat;
import cl.almejo.vsim.core.memory.MemoryFileProblem;
import cl.almejo.vsim.core.memory.MemoryFormats;
import cl.almejo.vsim.ui.i18n.Messages;

import java.io.IOException;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads and writes memory files in the formats of {@link MemoryFormats}, and words their problems for the user. */
public final class MemoryFileIo {

    /** A file that cannot be used: the message is already translated. */
    public static final class Unreadable extends Exception {
        private final String detail;

        public Unreadable(String message) {
            this(message, message);
        }

        /** {@code detail}: the one-line reason alone, for a message that already names the file and the cause. */
        public Unreadable(String message, String detail) {
            super(message);
            this.detail = detail;
        }

        /** The one-line reason, to put inside another message that already names the file. */
        public String detail() {
            return detail;
        }
    }

    private MemoryFileIo() {
    }

    /**
     * A file read: its contents, the format that read it, how many bytes it had, the name to show on the face and the
     * order of a binary file's bytes. A binary file has one byte per word until {@link #forMemory} groups them.
     */
    public record Loaded(MemoryFile file, MemoryFileFormat format, int size, String name, ByteOrder order) {

        public MemoryContents contents() {
            return file.contents();
        }

        /** The value of the memory's {@code source-format} parameter: how this file was read. */
        public String sourceFormat() {
            if (!format.binary()) {
                return MemoryTypes.SOURCE_FORMAT_TEXT;
            }
            return order == ByteOrder.BIG_ENDIAN ? MemoryTypes.SOURCE_FORMAT_BINARY_BIG_ENDIAN
                    : MemoryTypes.SOURCE_FORMAT_BINARY;
        }

        /** The parameters that remember where the contents came from. */
        public Map<String, Object> sourceParameters() {
            return Map.of(MemoryTypes.SOURCE, name, MemoryTypes.SOURCE_FORMAT, sourceFormat());
        }

        /** {@link #forMemory(long, int)} for the part {@code component} of the registry's type {@code type}. */
        Loaded forMemory(Component component, ComponentType type) throws Unreadable {
            MemoryTypes.Capacity capacity = MemoryTypes.capacityOf(component.typeId(),
                    type.resolveParameters(component.parameters()));
            return forMemory(capacity.words(), capacity.width());
        }

        /**
         * This file for a memory of {@code words} words of {@code width} bits: a binary one with its bytes grouped in
         * words, or refused when it does not fit; a text one as it is.
         */
        public Loaded forMemory(long words, int width) throws Unreadable {
            if (!format.binary()) {
                return this;
            }
            try {
                BinaryMemoryFormat.checkFits(size, words, width);
                return new Loaded(new MemoryFile(file.header(),
                        BinaryMemoryFormat.inWords(file.contents(), size, width, order)), format, size, name, order);
            } catch (MemoryFileProblem problem) {
                Object[] arguments = problem.arguments().stream().map(String::valueOf).toArray();
                throw new Unreadable(Messages.format("memory.file.problemNoLine", name,
                        Messages.format(problem.messageKey(), arguments)),
                        Messages.format(problem.messageKey(), arguments));
            }
        }
    }

    /** Reads {@code file} with the format that recognizes it ({@link MemoryFileEncoding#AUTO}). */
    public static MemoryFile read(Path file) throws Unreadable {
        return load(file, MemoryFileEncoding.AUTO).file();
    }

    /**
     * Reads {@code file}: text (UTF-8, any line ends, optional BOM) or binary, as {@code encoding} says
     * ({@link MemoryFormats#forBytes}).
     */
    public static Loaded load(Path file, MemoryFileEncoding encoding) throws Unreadable {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException exception) {
            throw new Unreadable(Messages.format("memory.file.unreadable", file.getFileName(),
                    String.valueOf(exception.getMessage())),
                    Messages.format("memory.file.technical", String.valueOf(exception.getMessage())));
        }
        String name = String.valueOf(file.getFileName());
        MemoryFileFormat format = MemoryFormats.forBytes(name, bytes, encoding);
        try {
            return new Loaded(format.read(bytes), format, bytes.length, name, encoding.byteOrder());
        } catch (MemoryFileProblem problem) {
            throw new Unreadable(describe(file, problem));
        } catch (RuntimeException exception) {
            // a format that fails in an unforeseen way is a file that cannot be read, never a crash of the caller
            throw new Unreadable(Messages.format("memory.file.unreadable", file.getFileName(),
                    String.valueOf(exception.getMessage())));
        }
    }

    public static void write(Path file, MemoryFileFormat format, MemoryFile contents, int width) throws Unreadable {
        try {
            Files.writeString(file, format.write(contents, width), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new Unreadable(Messages.format("memory.file.unwritable", file.getFileName(),
                    String.valueOf(exception.getMessage())));
        }
    }

    /** «programa.hex, línea 4: C6G1 no es hexadecimal». */
    public static String describe(Path file, MemoryFileProblem problem) {
        Object[] arguments = problem.arguments().stream().map(String::valueOf).toArray();
        if (problem.messageKey().equals("memory.file.notText")) {
            return Messages.format("memory.file.notText", file.getFileName());
        }
        if (problem.messageKey().equals("memory.file.binaryOverLimit")) {
            return Messages.format("memory.file.problemNoLine", file.getFileName(),
                    Messages.format(problem.messageKey(), arguments));
        }
        return Messages.format("memory.file.problem", file.getFileName(), problem.line(),
                Messages.format(problem.messageKey(), arguments));
    }

    /** {@code path} with the format's first extension when it has none (a Logisim file gets {@code .txt}). */
    public static Path withExtension(Path path, MemoryFileFormat format) {
        if (path.getFileName().toString().contains(".")) {
            return path;
        }
        List<String> extensions = format.extensions();
        String extension = extensions.isEmpty() ? ".txt" : extensions.get(0);
        return path.resolveSibling(path.getFileName() + extension.toLowerCase(Locale.ROOT));
    }
}
