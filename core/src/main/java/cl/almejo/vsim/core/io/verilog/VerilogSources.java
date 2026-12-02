package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The Verilog files a netlist's {@code src} attributes name ({@link YosysSource}), read from the JSON's folder when
 * they are there. Only files inside that folder are read (a symbolic link out of it is not followed), and a file that
 * is missing, too big or outside is not read and is reported with its reason: the machines' state names then fall
 * back to S0, S1… and the report says which file it could not read. A file is decoded as UTF-8 with replacement, so a
 * Latin-1 comment never drops it.
 */
public final class VerilogSources {

    private static final long LARGEST_FILE_BYTES = 5L * 1024 * 1024;
    private static final String MACHINE_CELL = "$fsm";

    /** Why a named file was not read. */
    public enum Reason {
        /** It is not in the folder, or cannot be opened. */
        MISSING(VerilogNotes.SOURCE_MISSING),
        /** It is over 5 MiB. */
        TOO_BIG(VerilogNotes.SOURCE_TOO_BIG),
        /** Its name leads out of the folder (by {@code ..}, an absolute path or a link). */
        OUTSIDE(VerilogNotes.SOURCE_OUTSIDE);

        private final String messageKey;

        Reason(String messageKey) {
            this.messageKey = messageKey;
        }
    }

    /** A file the netlist names and that was not read. */
    public record Unread(String name, Reason reason) {
    }

    /** The texts of the files read, in the order the netlist names them, and the ones that were not. */
    public record Read(List<String> texts, List<Unread> unread) {

        public Read {
            texts = List.copyOf(texts);
            unread = List.copyOf(unread);
        }

        /**
         * One note per unread file when {@code module} has a state machine (the only thing the texts are for); none
         * otherwise, so a design without machines gets no talk of files.
         */
        public List<ImportNote> notesFor(YosysModule module) {
            if (module.cells().values().stream().noneMatch(cell -> cell.type().equals(MACHINE_CELL))) {
                return List.of();
            }
            return unread.stream().map(file -> ImportNote.about(ImportNote.Kind.APPROXIMATED, module.name(),
                    file.reason().messageKey, file.name())).toList();
        }

        /** {@code result} with {@link #notesFor} {@code module} added, the notes in order of kind again. */
        public ImportResult addedTo(ImportResult result, YosysModule module) {
            List<ImportNote> extra = notesFor(module);
            if (extra.isEmpty()) {
                return result;
            }
            List<ImportNote> all = new ArrayList<>(result.notes());
            all.addAll(extra);
            all.sort(Comparator.comparing(ImportNote::kind));
            return new ImportResult(result.document(), all);
        }
    }

    private VerilogSources() {
    }

    /** The files {@code netlist} names, read from under {@code directory}. */
    public static Read read(Path directory, YosysNetlist netlist) {
        Path root = directory.toAbsolutePath().normalize();
        List<String> texts = new ArrayList<>();
        List<Unread> unread = new ArrayList<>();
        for (String name : names(netlist)) {
            Optional<Reason> problem = readInside(root, name, texts);
            problem.ifPresent(reason -> unread.add(new Unread(name, reason)));
        }
        return new Read(texts, unread);
    }

    private static Set<String> names(YosysNetlist netlist) {
        Set<String> names = new LinkedHashSet<>();
        for (YosysModule module : netlist.modules().values()) {
            YosysSource.of(module.attributes()).ifPresent(source -> names.addAll(YosysSource.files(source)));
            for (YosysCell cell : module.cells().values()) {
                cell.source().ifPresent(source -> names.addAll(YosysSource.files(source)));
            }
        }
        return names;
    }

    /** Adds the text of {@code name} to {@code texts}; why not, when it cannot. */
    private static Optional<Reason> readInside(Path root, String name, List<String> texts) {
        try {
            Path file = root.resolve(name).normalize();
            if (!file.startsWith(root)) {
                return Optional.of(Reason.OUTSIDE);
            }
            if (!Files.isRegularFile(file)) {
                return Optional.of(Reason.MISSING);
            }
            Path real = file.toRealPath();
            if (!real.startsWith(root.toRealPath())) {
                return Optional.of(Reason.OUTSIDE);
            }
            if (Files.size(real) > LARGEST_FILE_BYTES) {
                return Optional.of(Reason.TOO_BIG);
            }
            texts.add(new String(Files.readAllBytes(real), StandardCharsets.UTF_8));
            return Optional.empty();
        } catch (IOException | InvalidPathException | SecurityException unreadable) {
            return Optional.of(Reason.MISSING);
        }
    }
}
