package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.memory.BinaryMemoryFormat;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.memory.MemoryFileEncoding;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** Binary memory files (the «Binario» format): linking, reloading, importing, refusing and remembering the file. */
class MemoryBinaryFilesTest {

    private static final int ROM_32K = 32768;

    @TempDir
    Path folder;

    private final OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private final FakeLinkPrompts prompts = new FakeLinkPrompts();
    private final MemoryLinks links = new MemoryLinks(prompts, (file, command) -> true,
            MemoryLinks.PollScheduler.MANUAL);

    @AfterEach
    void close() {
        document.close();
    }

    /** Bytes made here (never a real ROM). */
    private static byte[] bytes(int count) {
        byte[] bytes = new byte[count];
        new Random(7).nextBytes(bytes);
        return bytes;
    }

    private Path write(String name, byte[] content) throws IOException {
        Path file = folder.resolve(name);
        Files.write(file, content);
        return file;
    }

    private Component rom(String words, int width) {
        return place(document, StandardComponentTypes.ROM, 0, 0,
                Map.of(MemoryTypes.WORDS, words, MemoryTypes.WIDTH, width));
    }

    private Component current(Component component) {
        return document.document().component(component.id()).orElseThrow();
    }

    @Test
    void aFileOf32768BytesFillsA32KByteRomAndRemembersItsName() throws IOException {
        byte[] content = bytes(ROM_32K);
        Component rom = rom("32768", 8);

        Optional<String> refusal = links.link(document, rom.id(), write("cartucho.gb", content));

        assertThat(refusal).isEmpty();
        MemoryContents contents = MemoryContents.decode((String) current(rom).parameters().get(MemoryTypes.CONTENTS));
        for (int address = 0; address < ROM_32K; address += 97) {
            assertThat(contents.word(address)).isEqualTo(content[address] & 0xFF);
        }
        assertThat(contents.highestAddress()).isLessThan(ROM_32K);
        assertThat(current(rom).parameters()).containsEntry(MemoryTypes.SOURCE, "cartucho.gb")
                .containsEntry(MemoryTypes.SOURCE_FORMAT, MemoryTypes.SOURCE_FORMAT_BINARY);
    }

    @Test
    void aTextLinkRemembersItsNameAndFormatToo() throws IOException {
        Component rom = rom("16", 8);

        links.link(document, rom.id(), write("rom.hex", "3A\nC6\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        assertThat(current(rom).parameters()).containsEntry(MemoryTypes.SOURCE, "rom.hex")
                .containsEntry(MemoryTypes.SOURCE_FORMAT, MemoryTypes.SOURCE_FORMAT_TEXT);
    }

    @Test
    void aBinaryFileInWordsThatAreNotWholeBytesIsRefusedAndNothingLoads() throws IOException {
        Component rom = rom("256", 12);
        long changes = document.changeCount();

        Optional<String> refusal = links.link(document, rom.id(), write("cartucho.gb", bytes(10)));

        assertThat(refusal).hasValueSatisfying(text -> assertThat(text).contains("cartucho.gb").contains("12"));
        assertThat(document.changeCount()).isEqualTo(changes);
        assertThat(current(rom).parameters().get(MemoryTypes.LINK)).isIn(null, "");
    }

    private long word(Component component, int address) {
        return MemoryContents.decode((String) current(component).parameters().get(MemoryTypes.CONTENTS)).word(address);
    }

    @Test
    void aMemoryOf32BitsTakesABinaryFileWithTheLowestByteFirst() throws IOException {
        Component rom = rom("16", 32);

        Optional<String> refusal = links.link(document, rom.id(), write("Image", new byte[]{0x13, 5, 0, 0, 7, 1}));

        assertThat(refusal).isEmpty();
        assertThat(word(rom, 0)).isEqualTo(0x513);
        assertThat(word(rom, 1)).isEqualTo(0x107);
    }

    @Test
    void theHighestByteFirstIsRememberedWhenTheFileIsReloaded() throws IOException {
        Path file = write("programa.bin", new byte[]{1, 2, 3, 4});
        Component rom = rom("16", 32);
        links.link(document, rom.id(), file, MemoryFileEncoding.BINARY_BIG_ENDIAN);
        assertThat(word(rom, 0)).isEqualTo(0x01020304);
        LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(document);
        watcher.poll();

        Files.write(file, new byte[]{5, 6, 7, 8, 9});
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(5)));
        watcher.poll();
        watcher.poll();

        assertThat(word(rom, 0)).isEqualTo(0x05060708);
        assertThat(word(rom, 1)).isEqualTo(0x09000000);
    }

    @Test
    void aBinaryFileLargerThanTheMemoryIsAProblemAndNothingIsCut() throws IOException {
        Component rom = rom("256", 8);
        long changes = document.changeCount();

        Optional<String> refusal = links.link(document, rom.id(), write("cartucho.gb", bytes(257)));

        assertThat(refusal).hasValueSatisfying(text -> assertThat(text).contains("257").contains("256"));
        assertThat(document.changeCount()).isEqualTo(changes);
    }

    @Test
    void theUserCanForceTheGroupWhenTheDetectionIsWrong() throws IOException {
        Component rom = rom("16", 8);
        Path file = write("notas.txt", "3A\nC6\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        links.link(document, rom.id(), file, MemoryFileEncoding.BINARY);

        assertThat(current(rom).parameters()).containsEntry(MemoryTypes.SOURCE_FORMAT,
                MemoryTypes.SOURCE_FORMAT_BINARY);
        assertThat(MemoryContents.decode((String) current(rom).parameters().get(MemoryTypes.CONTENTS)).word(0))
                .isEqualTo('3');
    }

    @Test
    void aLinkedBinaryReloadsWhenTheFileChanges() throws IOException {
        Path file = write("cartucho.gb", new byte[]{1, 2, 3});
        Component rom = rom("16", 8);
        links.link(document, rom.id(), file);
        LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(document);
        watcher.poll();

        Files.write(file, new byte[]{9, 8, 7, 6});
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(5)));
        watcher.poll();
        watcher.poll();

        MemoryContents contents = MemoryContents.decode((String) current(rom).parameters().get(MemoryTypes.CONTENTS));
        assertThat(contents.word(0)).isEqualTo(9);
        assertThat(contents.word(3)).isEqualTo(6);
        assertThat(watcher.problem(rom.id())).isEmpty();
    }

    private void change(Component component, Map<String, Object> changes) {
        document.execute(MemoryLinks.changing(document, current(component), changes, "command.reloadMemory"));
    }

    @Test
    void aLinkedBinaryIsGroupedAgainAtOnceWhenItsMemoryGetsAnotherWidth() throws IOException {
        Component rom = rom("16", 8);
        links.link(document, rom.id(), write("Image", new byte[]{0x13, 5, 0, 0, 7, 1}));
        LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(document);
        watcher.poll();

        change(rom, Map.of(MemoryTypes.WIDTH, 32));
        watcher.poll();

        assertThat(word(rom, 0)).isEqualTo(0x513);
        assertThat(word(rom, 1)).isEqualTo(0x107);
        long changes = document.changeCount();
        watcher.poll();
        assertThat(document.changeCount()).as("read once").isEqualTo(changes);
    }

    @Test
    void aLinkedBinaryThatNoLongerFitsIsAProblemUntilItsMemoryGrowsAgain() throws IOException {
        Component rom = rom("16", 8);
        links.link(document, rom.id(), write("cartucho.gb", bytes(12)));
        LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(document);
        watcher.poll();

        change(rom, Map.of(MemoryTypes.WORDS, "8"));
        watcher.poll();
        assertThat(watcher.problem(rom.id())).hasValueSatisfying(text -> assertThat(text).contains("12"));

        change(rom, Map.of(MemoryTypes.WORDS, "16"));
        watcher.poll();
        assertThat(watcher.problem(rom.id())).isEmpty();
    }

    @Test
    void aBinaryFileOfMoreThan32MegabytesSaysTheLimitWhateverTheMemory() throws IOException {
        Component rom = rom("16", 32);
        Path file = folder.resolve("Image");
        try (RandomAccessFile sparse = new RandomAccessFile(file.toFile(), "rw")) {
            sparse.setLength(BinaryMemoryFormat.MAXIMUM_BYTES + 1L);
        }

        Optional<String> refusal = links.link(document, rom.id(), file);

        assertThat(refusal).hasValueSatisfying(text -> assertThat(text).contains("Image").contains("32 MB")
                .doesNotContain("línea"));
    }

    @Test
    void aLinkedBinaryThatGrowsPastTheMemoryIsAProblemAndKeepsTheCopy() throws IOException {
        Path file = write("cartucho.gb", new byte[]{1, 2, 3});
        Component rom = rom("16", 8);
        links.link(document, rom.id(), file);
        LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(document);
        watcher.poll();
        long changes = document.changeCount();

        Files.write(file, bytes(17));
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(5)));
        watcher.poll();
        watcher.poll();

        assertThat(watcher.problem(rom.id())).hasValueSatisfying(text -> assertThat(text).contains("17"));
        assertThat(document.changeCount()).isEqualTo(changes);
    }

    @Test
    void theStoredFileNameSurvivesSavingAndOpening() throws Exception {
        Component rom = rom("16", 8);
        links.link(document, rom.id(), write("cartucho.gb", new byte[]{1, 2, 3}));
        String json = new CircuitFormat(document.registry()).write(document.document());

        assertThat(json).contains("cartucho.gb").contains("source-format").contains("binary");
    }

    @Test
    void aBinaryFileImportedAsAMemoryIsSizedToItAndNamed() throws IOException {
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(), List.of(new MemoryEditorExtension(
                new MemoryEditorLauncher(links), links)));
        EditorView view = new EditorView(document, services, NO_WINDOW);
        try {
            Path file = write("cartucho.gb", bytes(ROM_32K));

            view.openOrImportFiles(List.of(file), paths -> { }, Optional.of(new GridPoint(0, 0)));

            Component imported = document.document().components().get(0);
            assertThat(imported.parameters()).containsEntry(MemoryTypes.WORDS, "32768")
                    .containsEntry(MemoryTypes.WIDTH, 8).containsEntry(MemoryTypes.SOURCE, "cartucho.gb")
                    .containsEntry(MemoryTypes.SOURCE_FORMAT, MemoryTypes.SOURCE_FORMAT_BINARY);
        } finally {
            view.dispose();
        }
    }
}
