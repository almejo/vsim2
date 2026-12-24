package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «Cartucho Game Boy» keeps its ROM image with the memories' own machinery (spec 2026-12-23 §1): linking a binary
 * file, remembering its name, reloading it when it changes. The image here is made by the test, never a real game.
 */
class GameBoyCartridgeLinkTest {

    @TempDir
    Path folder;

    private final OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private final MemoryLinks links = new MemoryLinks(new FakeLinkPrompts(), (file, command) -> true,
            MemoryLinks.PollScheduler.MANUAL);

    @AfterEach
    void close() {
        document.close();
    }

    private Path image(int fill) throws IOException {
        byte[] bytes = new byte[0x8000];
        bytes[0] = (byte) fill;
        bytes[0x7FFF] = (byte) 0x7F;
        Path file = folder.resolve("juego.gb");
        Files.write(file, bytes);
        return file;
    }

    private Component cartridge() {
        return place(document, StandardComponentTypes.GAME_BOY_CARTRIDGE, 0, 0, Map.of());
    }

    private MemoryContents contentsOf(Component component) {
        return MemoryContents.decode((String) document.document().component(component.id()).orElseThrow()
                .parameters().get(MemoryTypes.CONTENTS));
    }

    @Test
    void linkingABinaryFileFillsTheContentsAndRemembersTheName() throws IOException {
        Component part = cartridge();

        Optional<String> refusal = links.link(document, part.id(), image(0x42));

        assertThat(refusal).isEmpty();
        assertThat(contentsOf(part).word(0)).isEqualTo(0x42);
        assertThat(contentsOf(part).word(0x7FFF)).isEqualTo(0x7F);
        assertThat(document.document().component(part.id()).orElseThrow().parameters())
                .containsEntry(MemoryTypes.SOURCE, "juego.gb")
                .containsEntry(MemoryTypes.SOURCE_FORMAT, MemoryTypes.SOURCE_FORMAT_BINARY);
        assertThat(document.history().undoDescription()).contains("command.linkMemory");
    }

    @Test
    void aFileBiggerThanTheBiggestRomIsRefused() throws IOException {
        Component part = cartridge();
        Path big = folder.resolve("grande.gb");
        Files.write(big, new byte[8 * 1024 * 1024 + 1]);

        assertThat(links.link(document, part.id(), big))
                .hasValueSatisfying(text -> assertThat(text).contains("grande.gb"));
        assertThat(contentsOf(part).count()).isZero();
    }

    @Test
    void theWatcherReloadsTheLinkedImageWhenItChanges() throws IOException {
        Component part = cartridge();
        Path file = image(0x01);
        links.link(document, part.id(), file);
        LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(document);
        watcher.poll();

        byte[] changed = new byte[0x8000];
        changed[0] = 0x09;
        Files.write(file, changed);
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(5)));
        watcher.poll();
        watcher.poll();

        assertThat(contentsOf(part).word(0)).isEqualTo(0x09);
        assertThat(contentsOf(part).word(0x7FFF)).isZero();
    }

    @Test
    void aMissingLinkedFileIsAProblemOfTheCartridge() throws IOException {
        Component part = cartridge();
        Path file = image(0x01);
        links.link(document, part.id(), file);
        Files.delete(file);
        LinkedMemoryWatcher watcher = new LinkedMemoryWatcher(document);

        watcher.poll();

        assertThat(watcher.problem(part.id())).isPresent();
    }

    @Test
    void theLinkOfACartridgeIsSeenAsALinkedMemory() throws IOException {
        Component part = cartridge();
        Path file = image(0x01);
        links.link(document, part.id(), file);

        assertThat(MemoryLinks.isLinkedByAny(document, file)).isTrue();
    }
}
