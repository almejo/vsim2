package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class YosysCommandTest {

    @TempDir
    Path folder;

    @Test
    void parseSplitsOnSpacesAndKeepsQuotedPartsTogether() {
        assertThat(YosysCommand.parse("docker run --rm -v \"/mi carpeta:/work\" 'yosys img'").words())
                .containsExactly("docker", "run", "--rm", "-v", "/mi carpeta:/work", "yosys img");
        assertThat(YosysCommand.parse("  yowasp-yosys  ").words()).containsExactly("yowasp-yosys");
        assertThat(YosysCommand.parse("").words()).isEmpty();
    }

    @Test
    void yosysComesBeforeYowaspYosys() {
        Set<String> available = Set.of("yosys", "yowasp-yosys");

        Optional<YosysCommand> found = YosysCommand.findOnPath(
                name -> available.contains(name) ? Optional.of(Path.of("/bin/" + name)) : Optional.empty());

        assertThat(found).contains(new YosysCommand(List.of(Path.of("/bin/yosys").toString())));
    }

    @Test
    void yowaspYosysIsTheSecondChoiceAndNothingFoundIsEmpty() {
        assertThat(YosysCommand.findOnPath(name -> name.equals("yowasp-yosys")
                ? Optional.of(Path.of("/x/yowasp-yosys")) : Optional.empty()))
                .contains(new YosysCommand(List.of(Path.of("/x/yowasp-yosys").toString())));
        assertThat(YosysCommand.findOnPath(name -> Optional.empty())).isEmpty();
    }

    @Test
    void theSystemPathFindsAnExecutableFileInsideItsFolders() throws IOException {
        Path program = Files.createFile(folder.resolve("yosys"));
        assertThat(program.toFile().setExecutable(true)).isTrue();

        assertThat(YosysCommand.systemPath(List.of(folder), Path.of("/no/home")).apply("yosys")).contains(program);
        assertThat(YosysCommand.systemPath(List.of(folder), Path.of("/no/home")).apply("yowasp-yosys")).isEmpty();
    }

    @Test
    void aFileThatIsNotExecutableDoesNotCount() throws IOException {
        Path program = Files.createFile(folder.resolve("yosys"));
        assumeTrue(program.toFile().setExecutable(false), "Windows has no executable permission to take away");

        assertThat(YosysCommand.systemPath(List.of(folder), Path.of("/no/home")).apply("yosys")).isEmpty();
    }

    @Test
    void theLocalBinOfTheHomeIsLookedInToo() throws IOException {
        Path bin = Files.createDirectories(folder.resolve(".local/bin"));
        Path program = Files.createFile(bin.resolve("yowasp-yosys"));
        assertThat(program.toFile().setExecutable(true)).isTrue();

        assertThat(YosysCommand.systemPath(List.of(), folder).apply("yowasp-yosys")).contains(program);
    }
}
