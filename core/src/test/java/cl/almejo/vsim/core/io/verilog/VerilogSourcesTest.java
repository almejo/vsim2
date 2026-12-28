package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.io.importing.ImportResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class VerilogSourcesTest {

    @TempDir
    Path folder;

    /** A netlist whose module {@code m} has one cell for each source and, when {@code machine}, a {@code $fsm}. */
    private static YosysNetlist netlist(boolean machine, String... sources) throws CircuitFormatException {
        StringBuilder cells = new StringBuilder();
        for (int index = 0; index < sources.length; index++) {
            cells.append(index == 0 ? "" : ",").append("\"c").append(index).append("\": {\"type\": \"$and\", ")
                    .append("\"attributes\": {\"src\": \"").append(escaped(sources[index])).append("\"}}");
        }
        if (machine) {
            cells.append(",\"f\": {\"type\": \"$fsm\"}");
        }
        String json = "{\"modules\": {\"m\": {\"attributes\": {\"src\": \"" + escaped(sources[0]) + "\"}, \"cells\": {"
                + cells + "}}}}";
        return YosysNetlistReader.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    /** {@code source} inside a JSON string: a Windows path has backslashes. */
    private static String escaped(String source) {
        return source.replace("\\", "\\\\");
    }

    private static YosysNetlist netlist(String... sources) throws CircuitFormatException {
        return netlist(true, sources);
    }

    @Test
    void readsTheFilesTheSrcAttributesNameFromTheJsonsFolder() throws Exception {
        Files.writeString(folder.resolve("un módulo.v"), "module m; endmodule");

        VerilogSources.Read read = VerilogSources.read(folder, netlist("un módulo.v:3.1-3.9", "un módulo.v:4.1-4.2"));

        assertThat(read.texts()).containsExactly("module m; endmodule");
        assertThat(read.unread()).isEmpty();
    }

    @Test
    void aFileThatIsNotThereIsReportedAsMissing() throws Exception {
        VerilogSources.Read read = VerilogSources.read(folder, netlist("falta.v:1.1-1.2"));

        assertThat(read.texts()).isEmpty();
        assertThat(read.unread()).containsExactly(
                new VerilogSources.Unread("falta.v", VerilogSources.Reason.MISSING));
    }

    @Test
    void aNameOutsideTheFolderIsNeverReadAndIsReported() throws Exception {
        Path outside = Files.writeString(folder.resolve("fuera.v"), "secreto");
        Path inner = Files.createDirectory(folder.resolve("adentro"));

        VerilogSources.Read relative = VerilogSources.read(inner, netlist("../fuera.v:1.1-1.2"));
        VerilogSources.Read absolute = VerilogSources.read(inner, netlist(outside.toAbsolutePath() + ":1.1-1.2"));

        assertThat(relative.texts()).isEmpty();
        assertThat(relative.unread()).extracting(VerilogSources.Unread::reason)
                .containsExactly(VerilogSources.Reason.OUTSIDE);
        assertThat(absolute.texts()).isEmpty();
        assertThat(absolute.unread()).extracting(VerilogSources.Unread::reason)
                .containsExactly(VerilogSources.Reason.OUTSIDE);
    }

    @Test
    void aSymbolicLinkOutOfTheFolderIsNotFollowed() throws Exception {
        Path outside = Files.writeString(folder.resolve("fuera.v"), "secreto");
        Path inner = Files.createDirectory(folder.resolve("adentro"));
        try {
            Files.createSymbolicLink(inner.resolve("enlace.v"), outside);
        } catch (UnsupportedOperationException | IOException noLinks) {
            assumeTrue(false, "no symbolic links here: " + noLinks);
        }

        VerilogSources.Read read = VerilogSources.read(inner, netlist("enlace.v:1.1-1.2"));

        assertThat(read.texts()).isEmpty();
        assertThat(read.unread()).extracting(VerilogSources.Unread::reason)
                .containsExactly(VerilogSources.Reason.OUTSIDE);
    }

    @Test
    void aFileOverFiveMebibytesIsReportedAsTooBig() throws Exception {
        byte[] big = new byte[5 * 1024 * 1024 + 1];
        Arrays.fill(big, (byte) ' ');
        Files.write(folder.resolve("grande.v"), big);

        VerilogSources.Read read = VerilogSources.read(folder, netlist("grande.v:1.1-1.2"));

        assertThat(read.texts()).isEmpty();
        assertThat(read.unread()).containsExactly(
                new VerilogSources.Unread("grande.v", VerilogSources.Reason.TOO_BIG));
    }

    @Test
    void aLatinOneCommentDoesNotDropTheFile() throws Exception {
        byte[] latinOne = "// estado inicial: reposo\nmodule m; // señal\nendmodule\n"
                .getBytes(StandardCharsets.ISO_8859_1);
        Files.write(folder.resolve("viejo.v"), latinOne);

        VerilogSources.Read read = VerilogSources.read(folder, netlist("viejo.v:2.1-2.9"));

        assertThat(read.unread()).isEmpty();
        assertThat(read.texts()).singleElement().satisfies(text -> {
            assertThat(text).contains("module m;").contains("endmodule");
        });
    }

    @Test
    void severalPlacesInOneSrcAreAllRead() throws IOException, CircuitFormatException {
        Files.writeString(folder.resolve("a.v"), "A");
        Files.writeString(folder.resolve("b.v"), "B");

        assertThat(VerilogSources.read(folder, netlist("a.v:1.1-1.2|b.v:2.1-2.2")).texts())
                .containsExactly("A", "B");
    }

    @Test
    void anUnreadFileIsANoteOnlyForAModuleWithAMachine() throws Exception {
        YosysNetlist withMachine = netlist(true, "falta.v:1.1-1.2");
        YosysNetlist withoutMachine = netlist(false, "falta.v:1.1-1.2");

        assertThat(VerilogSources.read(folder, withMachine).notesFor(withMachine.modules().get("m")))
                .singleElement().satisfies(note -> {
                    assertThat(note.kind()).isEqualTo(ImportNote.Kind.APPROXIMATED);
                    assertThat(note.circuit()).isEqualTo("m");
                    assertThat(note.messageKey()).isEqualTo(VerilogNotes.SOURCE_MISSING);
                    assertThat(note.arguments()).containsExactly("falta.v");
                });
        assertThat(VerilogSources.read(folder, withoutMachine).notesFor(withoutMachine.modules().get("m")))
                .isEmpty();
    }

    @Test
    void eachReasonHasItsNote() throws Exception {
        Files.writeString(folder.resolve("a.v"), "A");
        YosysNetlist netlist = netlist("falta.v:1.1-1.2", "../fuera.v:1.1-1.2");
        Path inner = Files.createDirectory(folder.resolve("adentro"));

        assertThat(VerilogSources.read(inner, netlist).notesFor(netlist.modules().get("m")))
                .extracting(ImportNote::messageKey)
                .containsExactly(VerilogNotes.SOURCE_MISSING, VerilogNotes.SOURCE_OUTSIDE);
    }

    @Test
    void theNotesAreAddedToAnImportResultInOrderOfKind() throws Exception {
        YosysNetlist netlist = netlist("falta.v:1.1-1.2");
        ImportNote different = ImportNote.about(ImportNote.Kind.DIFFERENT, "m", "x");
        ImportNote unsupported = ImportNote.about(ImportNote.Kind.UNSUPPORTED, "m", "y");
        ImportResult result = new ImportResult(new CircuitDocument(), List.of(different, unsupported));

        ImportResult added = VerilogSources.read(folder, netlist).addedTo(result, netlist.modules().get("m"));

        assertThat(added.notes()).extracting(ImportNote::messageKey)
                .containsExactly("x", "y", VerilogNotes.SOURCE_MISSING);
    }
}
