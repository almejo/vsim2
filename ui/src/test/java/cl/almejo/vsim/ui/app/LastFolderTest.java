package cl.almejo.vsim.ui.app;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class LastFolderTest {

    @TempDir
    private Path directory;
    private Path circuits;
    private Path used;
    private final AppPreferences preferences = AppPreferences.inMemory();
    private final LastFolder folder = new LastFolder(preferences, FileKind.CIRCUITS);

    @BeforeEach
    void makeTheFolders() throws IOException {
        circuits = Files.createDirectory(directory.resolve("circuits"));
        used = Files.createDirectory(directory.resolve("used"));
    }

    @Test
    void nothingRememberedStartsInDocuments() {
        assertThat(folder.circuitFirst(Optional.empty())).isEqualTo(UserFolders.documents());
        assertThat(folder.rememberedFirst(Optional.empty())).isEqualTo(UserFolders.documents());
    }

    @Test
    void theFolderOfTheLastFileIsRememberedInTheNextSession() {
        folder.remember(used.resolve("adder.vsim"));

        LastFolder nextSession = new LastFolder(preferences, FileKind.CIRCUITS);
        assertThat(nextSession.circuitFirst(Optional.empty())).isEqualTo(used);
    }

    @Test
    void theCircuitsFolderWinsOverTheLastUsedOne() {
        folder.remember(used.resolve("adder.vsim"));

        assertThat(folder.circuitFirst(Optional.of(circuits.resolve("counter.vsim")))).isEqualTo(circuits);
    }

    @Test
    void theLastUsedFolderWinsOverTheCircuitsWhenAskedFirst() {
        Optional<Path> circuit = Optional.of(circuits.resolve("counter.vsim"));
        assertThat(folder.rememberedFirst(circuit)).isEqualTo(circuits);

        folder.remember(used.resolve("program.hex"));

        assertThat(folder.rememberedFirst(circuit)).isEqualTo(used);
    }

    @Test
    void aRememberedFolderThatIsGoneIsSkipped() throws IOException {
        folder.remember(used.resolve("adder.vsim"));
        Files.delete(used);

        assertThat(folder.circuitFirst(Optional.empty())).isEqualTo(UserFolders.documents());
        assertThat(folder.rememberedFirst(Optional.of(circuits.resolve("counter.vsim")))).isEqualTo(circuits);
    }

    @Test
    void aCircuitsFolderThatIsGoneIsSkipped() throws IOException {
        folder.remember(used.resolve("adder.vsim"));
        Files.delete(circuits);

        assertThat(folder.circuitFirst(Optional.of(circuits.resolve("counter.vsim")))).isEqualTo(used);
    }

    @Test
    void eachKindOfFileRemembersItsOwnFolder() {
        folder.remember(used.resolve("adder.vsim"));
        new LastFolder(preferences, FileKind.MEMORIES).remember(circuits.resolve("program.hex"));

        assertThat(folder.circuitFirst(Optional.empty())).isEqualTo(used);
        assertThat(new LastFolder(preferences, FileKind.COMPONENTS).rememberedFirst(Optional.empty()))
                .isEqualTo(UserFolders.documents());
    }
}
