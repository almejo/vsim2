package cl.almejo.vsim.core.io.verilog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YosysRunTest {

    private static final Path FIXTURES = Path.of("src/test/resources/verilog");
    private static final YosysCommand COMMAND = new YosysCommand(List.of("fake-yosys"));
    private static final Duration LONG = Duration.ofSeconds(30);
    private static final String TWO_MODULES = """
            {"modules": {
              "hoja": {"ports": {}, "cells": {}, "netnames": {}},
              "cruce": {"ports": {}, "cells": {"u": {"type": "hoja", "connections": {}}}, "netnames": {}},
              "otro": {"ports": {}, "cells": {}, "netnames": {}}}}""";
    private static final String ONLY_OTRO = """
            {"modules": {"otro": {"attributes": {"top": 1}, "ports": {}, "cells": {}, "netnames": {}}}}""";

    @TempDir
    Path folder;

    private Path source(String name, String text) throws IOException {
        return Files.writeString(folder.resolve(name), text);
    }

    private static String fixture(String name) throws IOException {
        return Files.readString(FIXTURES.resolve(name));
    }

    @Test
    void writesTheScriptAndReadsOutJson() throws IOException, YosysFailure {
        Path file = source("sumador.v", "module sumador_restador; endmodule");
        FakeYosys yosys = FakeYosys.ending(FakeYosys.writing("out.json", fixture("sumador-restador.bloques.json")),
                "Warning: algo\n", 0);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS,
                "sumador_restador", () -> false);

        assertThat(yosys.commands).singleElement().isEqualTo(List.of("fake-yosys", "-q", "-p",
                YosysScripts.circuit(VerilogLevel.BLOCKS, List.of("sumador.v"), "sumador_restador")));
        assertThat(outcome.netlist()).isPresent();
        assertThat(outcome.netlist().orElseThrow().modules()).containsKey("sumador_restador");
        assertThat(outcome.errors()).isEmpty();
        assertThat(outcome.warnings()).extracting(YosysMessage::text).containsExactly("algo");
        assertThat(outcome.log()).contains("Warning: algo");
    }

    @Test
    void theSourcesAreCopiedIntoTheWorkingDirectoryUnderTheirNamesAndTheDirectoryGoesAway()
            throws IOException, YosysFailure {
        Path file = source("mi módulo.v", "module m; endmodule");
        List<List<String>> seenFiles = new java.util.ArrayList<>();
        FakeYosys yosys = FakeYosys.ending((command, directory) -> {
            try (var names = Files.list(directory)) {
                seenFiles.add(names.map(path -> path.getFileName().toString()).sorted().toList());
            }
            Files.writeString(directory.resolve("out.json"), fixture("mux2.bloques.json"));
        }, "", 0);

        new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BASIC_GATES, "mux2", () -> false);

        assertThat(seenFiles).containsExactly(List.of("mi módulo.v"));
        assertThat(yosys.directories.getFirst()).doesNotExist();
        assertThat(file).exists();
    }

    @Test
    void syntaxErrorGivesItsLineAndNoNetlist() throws IOException, YosysFailure {
        Path file = source("con-error.v", fixture("con-error.v"));
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { },
                "con-error.v:5: ERROR: syntax error, unexpected ';'\n", 1);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS,
                "con_error", () -> false);

        assertThat(outcome.netlist()).isEmpty();
        assertThat(outcome.errors()).containsExactly(new YosysMessage(Optional.of("con-error.v"), OptionalInt.of(5),
                "syntax error, unexpected ';'"));
        assertThat(outcome.log()).contains("ERROR");
    }

    @Test
    void cancelKillsTheProcessAndDeletesTheDirectory() throws IOException {
        Path file = source("a.v", "module a; endmodule");
        FakeYosys yosys = FakeYosys.hanging();
        AtomicBoolean cancelled = new AtomicBoolean();
        Thread canceller = Thread.ofPlatform().daemon().start(() -> {
            while (yosys.processes.isEmpty()) {
                Thread.onSpinWait();
            }
            cancelled.set(true);
        });

        assertThatThrownBy(() -> new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "a",
                cancelled::get)).isInstanceOfSatisfying(YosysFailure.class,
                failure -> assertThat(failure.reason()).isEqualTo(YosysFailure.Reason.CANCELLED));

        assertThat(yosys.processes.getFirst().destroyed).isTrue();
        assertThat(yosys.directories.getFirst()).doesNotExist();
        assertThat(canceller.isAlive()).isFalse();
    }

    @Test
    void timeoutIsAFailureWithItsReason() throws IOException {
        Path file = source("a.v", "module a; endmodule");
        FakeYosys yosys = FakeYosys.hanging();

        assertThatThrownBy(() -> new YosysRun(COMMAND, yosys, Duration.ofMillis(300)).circuit(List.of(file),
                VerilogLevel.BLOCKS, "a", () -> false)).isInstanceOfSatisfying(YosysFailure.class,
                failure -> assertThat(failure.reason()).isEqualTo(YosysFailure.Reason.TIMEOUT));

        assertThat(yosys.processes.getFirst().destroyed).isTrue();
        assertThat(yosys.directories.getFirst()).doesNotExist();
    }

    @Test
    void commandNotFoundIsAFailure() throws IOException {
        Path file = source("a.v", "module a; endmodule");
        List<Path> directories = new java.util.ArrayList<>();
        ProcessLauncher missing = (command, directory) -> {
            directories.add(directory);
            throw new IOException("Cannot run program \"fake-yosys\": error=2, No such file or directory");
        };

        assertThatThrownBy(() -> new YosysRun(COMMAND, missing, LONG).modules(List.of(file), () -> false))
                .isInstanceOfSatisfying(YosysFailure.class,
                        failure -> assertThat(failure.reason()).isEqualTo(YosysFailure.Reason.NOT_FOUND));
        assertThat(directories.getFirst()).doesNotExist();
        assertThatThrownBy(() -> new YosysRun(COMMAND, missing, LONG).version())
                .isInstanceOfSatisfying(YosysFailure.class,
                        failure -> assertThat(failure.reason()).isEqualTo(YosysFailure.Reason.NOT_FOUND));
    }

    @Test
    void versionIsTheFirstLineOfTheOutputOfDashV() throws YosysFailure {
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { }, "Yosys 0.71 (git sha1 b4c586fd3)\nmás\n", 0);

        assertThat(new YosysRun(COMMAND, yosys, LONG).version()).isEqualTo("Yosys 0.71 (git sha1 b4c586fd3)");
        assertThat(yosys.commands).containsExactly(List.of("fake-yosys", "-V"));
        assertThat(yosys.directories.getFirst()).doesNotExist();
    }

    @Test
    void aVersionThatFailsOrSaysNothingIsAFailure() {
        FakeYosys broken = FakeYosys.ending((command, directory) -> { }, "boom\n", 2);
        FakeYosys silent = FakeYosys.ending((command, directory) -> { }, "", 0);

        assertThatThrownBy(() -> new YosysRun(COMMAND, broken, LONG).version())
                .isInstanceOf(YosysFailure.class).hasMessageContaining("boom");
        assertThatThrownBy(() -> new YosysRun(COMMAND, silent, LONG).version()).isInstanceOf(YosysFailure.class);
    }

    @Test
    void modulesListsTheCandidatesAndGuessesTheTop() throws IOException, YosysFailure {
        Path file = source("a.v", "module hoja; endmodule");
        FakeYosys yosys = FakeYosys.ending((command, directory) -> {
            Files.writeString(directory.resolve("out.json"), TWO_MODULES);
            Files.writeString(directory.resolve("top.json"), ONLY_OTRO);
        }, "", 0);

        ModuleChoice choice = new YosysRun(COMMAND, yosys, LONG).modules(List.of(file), () -> false);

        assertThat(yosys.commands.getFirst()).containsExactly("fake-yosys", "-q", "-p",
                YosysScripts.modules(List.of("a.v")));
        assertThat(choice.modules()).containsExactly("cruce", "otro");
        assertThat(choice.top()).contains("otro");
    }

    @Test
    void modulesOfVerilogYosysRefusesIsARejectionWithItsLines() throws IOException {
        Path file = source("con-error.v", fixture("con-error.v"));
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { },
                "con-error.v:5: ERROR: syntax error, unexpected ';'\n", 1);

        assertThatThrownBy(() -> new YosysRun(COMMAND, yosys, LONG).modules(List.of(file), () -> false))
                .isInstanceOfSatisfying(YosysFailure.class, failure -> {
                    assertThat(failure.reason()).isEqualTo(YosysFailure.Reason.REJECTED);
                    assertThat(failure.errors()).singleElement().satisfies(message -> assertThat(message.line())
                            .hasValue(5));
                    assertThat(failure.log()).contains("syntax error");
                });
    }

    @Test
    void aSystemVerilogNameSlangCannotReadIsCopiedUnderASafeNameAndMessagesNameTheOriginal()
            throws IOException, YosysFailure {
        Path file = source("mi diseño.sv", "module a; endmodule");
        List<String> seen = new java.util.ArrayList<>();
        FakeYosys yosys = FakeYosys.ending((command, directory) -> {
            try (var names = Files.list(directory)) {
                seen.addAll(names.map(path -> path.getFileName().toString()).toList());
            }
        }, "mi_diseño.sv:2: ERROR: expected expression\n", 1);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "a",
                () -> false);

        assertThat(seen).containsExactly("mi_diseño.sv");
        assertThat(outcome.errors()).singleElement().satisfies(message -> {
            assertThat(message.file()).contains("mi diseño.sv");
            assertThat(message.line()).hasValue(2);
        });
    }

    @Test
    void theNetlistsSourceFilesAreReadBeforeTheDirectoryGoesAway() throws IOException, YosysFailure {
        Path file = source("detector-101.v", fixture("detector-101.v"));
        FakeYosys yosys = FakeYosys.ending(FakeYosys.writing("out.json", fixture("detector-101.bloques.json")), "", 0);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS,
                "detector_101", () -> false);

        assertThat(outcome.sources().texts()).isNotEmpty();
        assertThat(outcome.sources().texts().getFirst()).contains("module");
    }

    @Test
    void anOutputThatIsNotYosysJsonIsAnErrorNotACrash() throws IOException, YosysFailure {
        Path file = source("a.v", "module a; endmodule");
        FakeYosys yosys = FakeYosys.ending(FakeYosys.writing("out.json", "esto no es json"), "", 0);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "a",
                () -> false);

        assertThat(outcome.netlist()).isEmpty();
        assertThat(outcome.errors()).singleElement().satisfies(message -> {
            assertThat(message.kind()).isEqualTo(YosysMessage.Kind.NOT_A_NETLIST);
            assertThat(message.text()).isEmpty();
        });
    }

    @Test
    void aSilentFailureIsAnExitCodeMessageNotEnglishText() throws IOException, YosysFailure {
        Path file = source("a.v", "module a; endmodule");
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { }, "", 3);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "a",
                () -> false);

        assertThat(outcome.errors()).containsExactly(YosysMessage.exitCode(3));
        assertThat(YosysMessage.exitCode(3).kind()).isEqualTo(YosysMessage.Kind.EXIT_CODE);
        assertThat(YosysMessage.exitCode(3).text()).isEqualTo("3");
    }

    @Test
    void anOutputThatYosysNeverWroteIsANoOutputMessage() throws IOException, YosysFailure {
        Path file = source("a.v", "module a; endmodule");
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { }, "", 0);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "a",
                () -> false);

        assertThat(outcome.errors()).containsExactly(YosysMessage.noOutput());
    }

    @Test
    void aFailureWithOutputButNoErrorLineNorCrashSignatureIsAFailureWithItsCodeAndKeepsTheRawLog()
            throws IOException, YosysFailure {
        Path file = source("a.v", "module a; endmodule");
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { },
                "docker: Error response from daemon: no such image\n", 3);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "a",
                () -> false);

        assertThat(outcome.errors()).containsExactly(YosysMessage.failed(3));
        assertThat(YosysMessage.failed(3).kind()).isEqualTo(YosysMessage.Kind.FAILED);
        assertThat(outcome.log()).contains("no such image");
    }

    @Test
    void aWasmCrashShowsOneCrashRowNotTheNoteTextAndKeepsTheRawLog() throws IOException, YosysFailure {
        Path file = source("tb.sv", "module tb; endmodule");
        String crash = "   14: 0x101d469 - yosys.wasm!slang_frontend::Switch::lower(slang_frontend::NetlistContext&)\n"
                + "note: using the `WASMTIME_BACKTRACE_DETAILS=1` environment variable may show more debugging "
                + "information\n\nCaused by:\n    wasm trap: call stack exhausted\n";
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { }, crash, 1);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "tb",
                () -> false);

        assertThat(outcome.errors()).containsExactly(YosysMessage.crashed());
        assertThat(outcome.log()).contains("wasm trap");
    }

    @Test
    void theKindOfAMissingModuleSurvivesTheRenamingOfTheFiles() throws IOException, YosysFailure {
        Path file = source("mi módulo.sv", "module a; endmodule");
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { },
                "mi_módulo.sv:3: ERROR: unknown module 'hoja'\nERROR: Design elaboration failed; see full log\n", 1);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "a",
                () -> false);

        assertThat(outcome.errors()).singleElement().extracting(YosysMessage::kind)
                .isEqualTo(YosysMessage.Kind.MISSING_MODULE);
    }

    private static final String SLANG_REFUSES = "m.sv:14: ERROR: reading net state during design initialization "
            + "unsupported\nERROR: Design elaboration failed; see full log for details\n";

    /** Yosys as two fakes: one answers the scripts that read with slang, the other the rest. */
    private static ProcessLauncher bySlang(FakeYosys withSlang, FakeYosys withoutSlang) {
        return (command, directory) -> (String.join(" ", command).contains("read_slang") ? withSlang : withoutSlang)
                .start(command, directory);
    }

    @Test
    void whenSlangRefusesTheCircuitIsReadAgainWithTheClassicReader() throws IOException, YosysFailure {
        Path file = source("m.sv", "module m; endmodule");
        FakeYosys slang = FakeYosys.ending((command, directory) -> { }, SLANG_REFUSES, 1);
        FakeYosys classic = FakeYosys.ending(FakeYosys.writing("out.json", fixture("mux2.bloques.json")), "", 0);

        YosysOutcome outcome = new YosysRun(COMMAND, bySlang(slang, classic), LONG).circuit(List.of(file),
                VerilogLevel.BLOCKS, "mux2", () -> false);

        assertThat(slang.commands).singleElement().isEqualTo(List.of("fake-yosys", "-q", "-p",
                YosysScripts.circuit(VerilogLevel.BLOCKS, List.of("m.sv"), "mux2")));
        assertThat(classic.commands).singleElement().isEqualTo(List.of("fake-yosys", "-q", "-p",
                YosysScripts.circuit(VerilogLevel.BLOCKS, List.of("m.sv"), "mux2", YosysScripts.Reader.CLASSIC)));
        assertThat(outcome.netlist()).isPresent();
        assertThat(outcome.errors()).isEmpty();
    }

    @Test
    void whenYosysHasNoReadSlangTheCircuitIsReadWithTheClassicReader() throws IOException, YosysFailure {
        Path file = source("m.sv", "module m; endmodule");
        FakeYosys old = FakeYosys.ending((command, directory) -> { },
                "ERROR: No such command: read_slang (type 'help' for a command overview)\n", 1);
        FakeYosys classic = FakeYosys.ending(FakeYosys.writing("out.json", fixture("mux2.bloques.json")), "", 0);

        YosysOutcome outcome = new YosysRun(COMMAND, bySlang(old, classic), LONG).circuit(List.of(file),
                VerilogLevel.BLOCKS, "mux2", () -> false);

        assertThat(classic.commands).hasSize(1);
        assertThat(outcome.netlist()).isPresent();
    }

    @Test
    void whenBothReadersRefuseTheErrorsAreSlangs() throws IOException, YosysFailure {
        Path file = source("m.sv", "module m; endmodule");
        FakeYosys slang = FakeYosys.ending((command, directory) -> { }, SLANG_REFUSES, 1);
        FakeYosys classic = FakeYosys.ending((command, directory) -> { }, "m.sv:3: ERROR: syntax error\n", 1);

        YosysOutcome outcome = new YosysRun(COMMAND, bySlang(slang, classic), LONG).circuit(List.of(file),
                VerilogLevel.BLOCKS, "m", () -> false);

        assertThat(classic.commands).hasSize(1);
        assertThat(outcome.netlist()).isEmpty();
        assertThat(outcome.errors()).extracting(YosysMessage::text).contains(
                "reading net state during design initialization unsupported");
        assertThat(outcome.log()).isEqualTo(SLANG_REFUSES);
    }

    @Test
    void aFailureThatIsNotSlangsIsNotReadAgain() throws IOException, YosysFailure {
        Path file = source("m.sv", "module m; endmodule");
        FakeYosys slang = FakeYosys.ending((command, directory) -> { }, "ERROR: Module `\\x' not found!\n", 1);
        FakeYosys classic = FakeYosys.ending(FakeYosys.writing("out.json", fixture("mux2.bloques.json")), "", 0);

        YosysOutcome outcome = new YosysRun(COMMAND, bySlang(slang, classic), LONG).circuit(List.of(file),
                VerilogLevel.BLOCKS, "x", () -> false);

        assertThat(classic.commands).isEmpty();
        assertThat(outcome.netlist()).isEmpty();
    }

    @Test
    void aVerilogFileIsNeverReadAgain() throws IOException, YosysFailure {
        Path file = source("m.v", "module m; endmodule");
        FakeYosys yosys = FakeYosys.ending((command, directory) -> { }, SLANG_REFUSES, 1);

        YosysOutcome outcome = new YosysRun(COMMAND, yosys, LONG).circuit(List.of(file), VerilogLevel.BLOCKS, "m",
                () -> false);

        assertThat(yosys.commands).hasSize(1);
        assertThat(outcome.netlist()).isEmpty();
    }

    @Test
    void aTimeoutOrACancelOfSlangsRunIsNotReadAgain() throws IOException {
        Path file = source("m.sv", "module m; endmodule");
        FakeYosys hanging = FakeYosys.hanging();
        FakeYosys classic = FakeYosys.ending((command, directory) -> { }, "", 0);

        assertThatThrownBy(() -> new YosysRun(COMMAND, bySlang(hanging, classic), Duration.ofMillis(200)).circuit(
                List.of(file), VerilogLevel.BLOCKS, "m", () -> false)).isInstanceOfSatisfying(YosysFailure.class,
                failure -> assertThat(failure.reason()).isEqualTo(YosysFailure.Reason.TIMEOUT));

        assertThat(classic.commands).isEmpty();
    }

    @Test
    void whenSlangRefusesTheModulesAreListedAgainWithTheClassicReader() throws IOException, YosysFailure {
        Path file = source("m.sv", "module m; endmodule");
        FakeYosys slang = FakeYosys.ending((command, directory) -> { }, SLANG_REFUSES, 1);
        FakeYosys classic = FakeYosys.ending((command, directory) -> {
            Files.writeString(directory.resolve("out.json"), TWO_MODULES);
            Files.writeString(directory.resolve("top.json"), ONLY_OTRO);
        }, "", 0);

        ModuleChoice choice = new YosysRun(COMMAND, bySlang(slang, classic), LONG).modules(List.of(file),
                () -> false);

        assertThat(classic.commands.getFirst()).containsExactly("fake-yosys", "-q", "-p",
                YosysScripts.modules(List.of("m.sv"), YosysScripts.Reader.CLASSIC));
        assertThat(choice.modules()).containsExactly("cruce", "otro");
    }

    @Test
    void whenBothReadersRefuseTheModulesFailureCarriesSlangsErrors() throws IOException {
        Path file = source("m.sv", "module m; endmodule");
        FakeYosys slang = FakeYosys.ending((command, directory) -> { }, SLANG_REFUSES, 1);
        FakeYosys classic = FakeYosys.ending((command, directory) -> { }, "m.sv:3: ERROR: syntax error\n", 1);

        assertThatThrownBy(() -> new YosysRun(COMMAND, bySlang(slang, classic), LONG).modules(List.of(file),
                () -> false)).isInstanceOfSatisfying(YosysFailure.class, failure -> {
                    assertThat(failure.reason()).isEqualTo(YosysFailure.Reason.REJECTED);
                    assertThat(failure.errors()).extracting(YosysMessage::text).contains(
                            "reading net state during design initialization unsupported");
                    assertThat(failure.log()).isEqualTo(SLANG_REFUSES);
                });
    }
}
