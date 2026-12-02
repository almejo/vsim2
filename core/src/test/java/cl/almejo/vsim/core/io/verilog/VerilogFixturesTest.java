package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Verilog fixtures: each example of {@code examples/verilog} (copied here) plus the extra sources, and the JSON
 * Yosys wrote for them at each level. {@code detector-101-sv.read-verilog.json} is the SystemVerilog detector read by
 * {@code read_verilog -sv} instead of slang (same script otherwise), the shape whose {@code $fsm} cell carries the
 * {@code enum_value_*} attributes. Regenerate the JSON after changing a source or {@link YosysScripts}, from the
 * repository root: {@code VSIM_WRITE_VERILOG_FIXTURES=1 ./gradlew :core:test --tests
 * '*VerilogFixturesTest.writeTheFixtures'} (needs {@code yosys} or {@code yowasp-yosys} on the PATH).
 */
class VerilogFixturesTest {

    static final Path FIXTURES = Path.of("src/test/resources/verilog");
    private static final Path EXAMPLES = Path.of("../examples/verilog");

    /** Fixture name (file name without {@code .v}) to its top module. The error fixture has no JSON. */
    static final Map<String, String> TOP_MODULES = Map.ofEntries(
            Map.entry("mux2", "mux2"),
            Map.entry("sumador-restador", "sumador_restador"),
            Map.entry("contador", "contador"),
            Map.entry("semaforo", "semaforo"),
            Map.entry("detector-101", "detector_101"),
            Map.entry("detector-101-sv", "detector_101_sv"),
            Map.entry("paquete-sv", "paquete_sv"),
            Map.entry("buses", "buses"),
            Map.entry("maquina-rara", "maquina_rara"),
            Map.entry("maquina-sincrona", "maquina_sincrona"),
            Map.entry("maquina-reset-bajo", "maquina_reset_bajo"),
            Map.entry("desplazamientos", "desplazamientos"),
            Map.entry("cerrojo", "cerrojo"),
            Map.entry("inicial", "inicial"),
            Map.entry("indefinidos", "indefinidos"),
            Map.entry("reinicio-cinco", "reinicio_cinco"),
            Map.entry("indice-variable", "indice_variable"),
            Map.entry("alu-8", "alu_8"),
            Map.entry("contador-comparador", "contador_comparador"),
            Map.entry("dos-maquinas", "dos_maquinas"));

    private static final List<String> EXAMPLE_NAMES =
            List.of("mux2", "sumador-restador", "contador", "semaforo", "detector-101",
                    "detector-101-sv");

    @Test
    @EnabledIfEnvironmentVariable(named = "VSIM_WRITE_VERILOG_FIXTURES", matches = "1")
    void writeTheFixtures() throws IOException, InterruptedException {
        Path command = findYosys();
        for (Map.Entry<String, String> fixture : TOP_MODULES.entrySet()) {
            for (VerilogLevel level : VerilogLevel.values()) {
                String json = runYosys(command, fixture.getKey(), fixture.getValue(), level);
                Files.writeString(FIXTURES.resolve(fixture.getKey() + "." + suffix(level) + ".json"), json);
            }
        }
    }

    @Test
    void theExamplesAreTheFixturesSources() throws IOException {
        for (String name : EXAMPLE_NAMES) {
            assertThat(Files.readString(FIXTURES.resolve(sourceFileName(name))))
                    .as(name)
                    .isEqualTo(Files.readString(EXAMPLES.resolve(sourceFileName(name))));
        }
    }

    @Test
    void everySourceHasItsJsonAtBothLevels() {
        for (String name : TOP_MODULES.keySet()) {
            for (VerilogLevel level : VerilogLevel.values()) {
                assertThat(FIXTURES.resolve(name + "." + suffix(level) + ".json")).as(name + " " + level).exists();
            }
        }
        assertThat(FIXTURES.resolve("con-error.v")).exists();
    }

    /** The source file of a fixture: {@code .v}, or {@code .sv} for the SystemVerilog ones (name ending in -sv). */
    static String sourceFileName(String name) {
        return name + (name.endsWith("-sv") ? ".sv" : ".v");
    }

    /** The suffix of a level's JSON fixture: {@code bloques} or {@code compuertas}. */
    static String suffix(VerilogLevel level) {
        return level == VerilogLevel.BLOCKS ? "bloques" : "compuertas";
    }

    private static Path findYosys() {
        for (String directory : System.getenv("PATH").split(java.io.File.pathSeparator)) {
            for (String name : List.of("yosys", "yowasp-yosys")) {
                Path candidate = Path.of(directory, name);
                if (Files.isExecutable(candidate)) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("yosys or yowasp-yosys is not on the PATH");
    }

    private static String runYosys(Path command, String name, String top, VerilogLevel level)
            throws IOException, InterruptedException {
        Path directory = Files.createTempDirectory("vsim-fixture");
        try {
            Files.copy(FIXTURES.resolve(sourceFileName(name)), directory.resolve(sourceFileName(name)));
            Process process = new ProcessBuilder(command.toString(), "-q", "-p",
                    YosysScripts.circuit(level, List.of(sourceFileName(name)), top))
                    .directory(directory.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(directory.resolve("log.txt").toFile())
                    .start();
            if (!process.waitFor(10, TimeUnit.MINUTES) || process.exitValue() != 0) {
                process.destroyForcibly();
                throw new IllegalStateException("Yosys failed on " + name + ": "
                        + Files.readString(directory.resolve("log.txt")));
            }
            return Files.readString(directory.resolve(YosysScripts.OUTPUT_FILE));
        } finally {
            try (Stream<Path> files = Files.list(directory)) {
                for (Path file : files.toList()) {
                    Files.delete(file);
                }
            }
            Files.delete(directory);
        }
    }
}
