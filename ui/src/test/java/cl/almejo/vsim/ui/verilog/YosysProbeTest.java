package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.ProcessLauncher;
import cl.almejo.vsim.core.io.verilog.YosysCommand;
import cl.almejo.vsim.core.io.verilog.YosysFailure;
import cl.almejo.vsim.core.io.verilog.YosysVersion;
import cl.almejo.vsim.ui.app.AppPreferences;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class YosysProbeTest {

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final List<Runnable> workerQueue = new ArrayList<>();
    private final List<YosysProbe.Status> heard = new ArrayList<>();
    private final Executor queued = workerQueue::add;

    private static final Path YOSYS = Path.of("/usr/bin/yosys");
    private static final Path YOWASP = Path.of("/usr/bin/yowasp-yosys");
    private static final Function<String, Optional<Path>> FINDS_YOSYS = name -> name.equals("yosys")
            ? Optional.of(YOSYS) : Optional.empty();
    private static final Function<String, Optional<Path>> FINDS_NOTHING = name -> Optional.empty();

    private static FakeYosysLauncher answering(String version) {
        return new FakeYosysLauncher((command, directory) -> version);
    }

    private void runWorker() {
        List<Runnable> tasks = new ArrayList<>(workerQueue);
        workerQueue.clear();
        tasks.forEach(Runnable::run);
    }

    @Test
    void theAnswerComesAfterTheWorkerRunsNotBefore() {
        YosysProbe probe = new YosysProbe(FINDS_YOSYS, answering("Yosys 0.71 (git sha1 b4c586fd3)\n"), queued,
                Runnable::run);

        probe.requestStatus(preferences, heard::add);

        assertThat(heard).containsExactly(new YosysProbe.Status.Searching());
        runWorker();
        assertThat(heard).hasSize(2);
        assertThat(heard.get(1)).isInstanceOfSatisfying(YosysProbe.Status.Ready.class, ready -> {
            assertThat(ready.display()).isEqualTo("yosys 0.71");
            assertThat(ready.command().words()).containsExactly(YOSYS.toString());
        });
    }

    @Test
    void theSecondCheckAnswersAtOnceFromWhatIsKnown() {
        FakeYosysLauncher launcher = answering("Yosys 0.71\n");
        YosysProbe probe = new YosysProbe(FINDS_YOSYS, launcher, Runnable::run, Runnable::run);
        probe.requestStatus(preferences, status -> { });

        probe.requestStatus(preferences, heard::add);

        assertThat(heard).singleElement().isInstanceOf(YosysProbe.Status.Ready.class);
        assertThat(launcher.commands).hasSize(1);
    }

    @Test
    void twoChecksWhileOneRunsShareIt() {
        FakeYosysLauncher launcher = answering("Yosys 0.71\n");
        YosysProbe probe = new YosysProbe(FINDS_YOSYS, launcher, queued, Runnable::run);

        probe.requestStatus(preferences, heard::add);
        probe.requestStatus(preferences, heard::add);
        runWorker();

        assertThat(launcher.commands).hasSize(1);
        assertThat(heard.stream().filter(YosysProbe.Status.Ready.class::isInstance)).hasSize(2);
    }

    @Test
    void noYosysOnThePathIsMissingWithoutAReason() {
        YosysProbe probe = new YosysProbe(FINDS_NOTHING, answering(""), Runnable::run, Runnable::run);

        probe.requestStatus(preferences, heard::add);

        assertThat(heard.getLast()).isEqualTo(new YosysProbe.Status.Missing(Optional.empty()));
    }

    @Test
    void aCommandThatDoesNotRunIsMissingWithItsReason() {
        preferences.setYosysCommand(Optional.of("no-existe"));
        ProcessLauncherThatCannotStart launcher = new ProcessLauncherThatCannotStart();
        YosysProbe probe = new YosysProbe(FINDS_YOSYS, launcher, Runnable::run, Runnable::run);

        probe.requestStatus(preferences, heard::add);

        assertThat(heard.getLast()).isInstanceOfSatisfying(YosysProbe.Status.Missing.class,
                missing -> assertThat(missing.reason()).contains(YosysFailure.Reason.NOT_FOUND));
    }

    @Test
    void theConfiguredCommandWinsOverThePathAndForgetAsksAgain() {
        preferences.setYosysCommand(Optional.of("docker run --rm yosys"));
        FakeYosysLauncher launcher = answering("Yosys 0.71\n");
        YosysProbe probe = new YosysProbe(FINDS_YOSYS, launcher, Runnable::run, Runnable::run);

        probe.requestStatus(preferences, heard::add);
        probe.forget();
        probe.requestStatus(preferences, heard::add);

        assertThat(launcher.commands).hasSize(2);
        assertThat(launcher.commands.getFirst()).containsExactly("docker", "run", "--rm", "yosys", "-V");
        assertThat(probe.commandFor(preferences).orElseThrow().words()).containsExactly("docker", "run", "--rm",
                "yosys");
    }

    @Test
    void aVersionWithoutTheYosysWordShowsOnlyTheProgram() {
        YosysProbe.Status.Ready ready = new YosysProbe.Status.Ready(
                new YosysCommand(List.of("/usr/bin/yowasp-yosys")), "otra");

        assertThat(ready.display()).isEqualTo("yowasp-yosys");
    }

    /** A launcher whose program does not exist. */
    private static final class ProcessLauncherThatCannotStart
            implements ProcessLauncher {
        @Override
        public Process start(List<String> command, Path workingDirectory) throws IOException {
            throw new IOException("Cannot run program \"" + command.getFirst() + "\"");
        }
    }

    @Test
    void aYosysOlderThanTheMinimumIsTooOldAndTheMinimumItselfIsReady() {
        YosysProbe old = new YosysProbe(FINDS_YOSYS, answering("Yosys 0.66 (git sha1 x)\n"), Runnable::run,
                Runnable::run);
        YosysProbe exact = new YosysProbe(FINDS_YOSYS, answering("Yosys 0.67\n"), Runnable::run, Runnable::run);
        List<YosysProbe.Status> exactHeard = new ArrayList<>();

        old.requestStatus(preferences, heard::add);
        exact.requestStatus(preferences, exactHeard::add);

        assertThat(heard.getLast()).isInstanceOfSatisfying(YosysProbe.Status.TooOld.class, tooOld -> {
            assertThat(tooOld.found()).isEqualTo(new YosysVersion(0, 66));
            assertThat(tooOld.command().words()).containsExactly(YOSYS.toString());
        });
        assertThat(exactHeard.getLast()).isInstanceOf(YosysProbe.Status.Ready.class);
    }

    @Test
    void aVersionLineThatHasNoNumberIsGivenTheBenefitOfTheDoubt() {
        YosysProbe probe = new YosysProbe(FINDS_YOSYS, answering("Yosys dev (git sha1 x)\n"), Runnable::run,
                Runnable::run);

        probe.requestStatus(preferences, heard::add);

        assertThat(heard.getLast()).isInstanceOf(YosysProbe.Status.Ready.class);
    }

    @Test
    void anOldNativeYosysGivesWayToYowaspAndTheImportRunsYowasp() {
        Function<String, Optional<Path>> findsBoth = name -> Optional.of(Path.of("/usr/bin/" + name));
        FakeYosysLauncher launcher = new FakeYosysLauncher((command, directory) ->
                command.getFirst().equals(YOSYS.toString()) ? "Yosys 0.33 (git sha1 x)\n"
                        : "Yosys 0.71 (git sha1 y)\n");
        YosysProbe probe = new YosysProbe(findsBoth, launcher, Runnable::run, Runnable::run);

        probe.requestStatus(preferences, heard::add);

        assertThat(heard.getLast()).isInstanceOfSatisfying(YosysProbe.Status.Ready.class,
                ready -> assertThat(ready.command().words()).containsExactly(YOWASP.toString()));
        assertThat(probe.commandFor(preferences).orElseThrow().words())
                .containsExactly(YOWASP.toString());
    }

    @Test
    void whenEveryYosysOnThePathIsOldTheFirstOneIsReportedTooOld() {
        Function<String, Optional<Path>> findsBoth = name -> Optional.of(Path.of("/usr/bin/" + name));
        YosysProbe probe = new YosysProbe(findsBoth, answering("Yosys 0.50\n"), Runnable::run, Runnable::run);

        probe.requestStatus(preferences, heard::add);

        assertThat(heard.getLast()).isInstanceOfSatisfying(YosysProbe.Status.TooOld.class,
                tooOld -> assertThat(tooOld.command().words()).containsExactly(YOSYS.toString()));
    }
}
