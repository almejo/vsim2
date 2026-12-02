package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.importing.ImportResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Runs the Yosys that is installed (these tests are skipped where there is none; the first YoWASP run is slow). */
class YosysRunRealTest {

    private static final Path FIXTURES = Path.of("src/test/resources/verilog");

    @TempDir
    Path folder;

    private YosysRun run;

    @BeforeEach
    void findYosys() {
        Optional<YosysCommand> command = YosysCommand.findOnPath(YosysCommand.systemPath());
        assumeTrue(command.isPresent(), "no Yosys on this machine");
        run = new YosysRun(command.get(), ProcessLauncher.system(), Duration.ofMinutes(5));
    }

    @Test
    void syntaxErrorGivesItsLineAndNoNetlist() throws IOException, YosysFailure {
        Path file = Files.copy(FIXTURES.resolve("con-error.v"), folder.resolve("con-error.v"));

        YosysOutcome outcome = run.circuit(List.of(file), VerilogLevel.BLOCKS, "con_error", () -> false);

        assertThat(outcome.netlist()).isEmpty();
        assertThat(outcome.errors()).anySatisfy(message -> {
            assertThat(message.file()).contains("con-error.v");
            assertThat(message.line()).hasValue(5);
        });
    }

    @Test
    void twoFilesWithSpacesAndAccentsImport() throws IOException, YosysFailure {
        Path first = Files.writeString(folder.resolve("mi módulo.v"),
                "module hoja(input a, output y); assign y = ~a; endmodule\n");
        Path second = Files.writeString(folder.resolve("cruce con ñ.v"),
                "module cruce(input a, output y); hoja h(.a(a), .y(y)); endmodule\n");

        YosysOutcome outcome = run.circuit(List.of(first, second), VerilogLevel.BLOCKS, "cruce", () -> false);

        assertThat(outcome.errors()).isEmpty();
        assertThat(outcome.netlist().orElseThrow().modules()).containsKey("cruce");
    }

    @Test
    void modulesListsBothAndGuessesTheTop() throws IOException, YosysFailure {
        Path file = Files.writeString(folder.resolve("a.v"), """
                module hoja(input a, output y); assign y = ~a; endmodule
                module cruce(input a, output y); hoja h(.a(a), .y(y)); endmodule
                module otro(input b, output z); assign z = b; endmodule
                """);

        ModuleChoice choice = run.modules(List.of(file), () -> false);

        assertThat(choice.modules()).containsExactly("cruce", "otro");
        assertThat(choice.top()).isPresent();
    }

    @Test
    void theVersionIsYosysOwn() throws YosysFailure {
        assertThat(run.version()).startsWith("Yosys");
    }

    @Test
    void aSystemVerilogMachineImportsWithItsStateNamesReadFromTheCopiedSource() throws IOException, YosysFailure {
        Path file = Files.copy(FIXTURES.resolve("detector-101-sv.sv"), folder.resolve("detector-101-sv.sv"));

        YosysOutcome outcome = run.circuit(List.of(file), VerilogLevel.BLOCKS, "detector_101_sv", () -> false);

        assertThat(outcome.errors()).isEmpty();
        assertThat(outcome.sources().unread()).isEmpty();
        ImportResult result = VerilogImporter.importModule(outcome.netlist().orElseThrow(), "detector_101_sv",
                StandardComponentTypes.registry(), outcome.sources().texts());
        assertThat(result.document().definitions()).hasSize(1);
    }
}
