package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.ProcessLauncher;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;

class YosysCommandPanelTest {

    private final List<Runnable> workerQueue = new ArrayList<>();
    private final Executor queued = workerQueue::add;

    @BeforeEach
    void language() {
        Messages.initialize(Messages.SPANISH);
    }

    private static YosysProbe probe(ProcessLauncher launcher, boolean onPath) {
        return new YosysProbe(name -> onPath && name.equals("yosys") ? Optional.of(Path.of("yosys"))
                : Optional.empty(), launcher, Runnable::run, Runnable::run);
    }

    private YosysCommandPanel panel(YosysProbe probe, String current) {
        return new YosysCommandPanel(probe, current, queued, Runnable::run);
    }

    private void runWorker() {
        List<Runnable> tasks = new ArrayList<>(workerQueue);
        workerQueue.clear();
        tasks.forEach(Runnable::run);
    }

    @Test
    void theFieldStartsWithTheCurrentCommand() {
        YosysCommandPanel panel = panel(probe((command, directory) -> null, true), "docker run yosys");

        assertThat(panel.text()).isEqualTo("docker run yosys");
    }

    @Test
    void testRunsDashVWithTheTypedCommandOffTheEventThreadAndShowsTheVersion() {
        List<List<String>> ran = new ArrayList<>();
        YosysProbe probe = probe(new FakeYosysLauncher((command, directory) -> {
            ran.add(command);
            return "Yosys 0.71 (git sha1 abc)\n";
        }), true);
        YosysCommandPanel panel = panel(probe, "");
        panel.field().setText("  docker run yosys ");

        panel.testButton().doClick();

        assertThat(panel.resultLine().getText()).isEqualTo("Probando…");
        assertThat(ran).isEmpty();
        runWorker();
        assertThat(ran).containsExactly(List.of("docker", "run", "yosys", "-V"));
        assertThat(panel.resultLine().getText()).isEqualTo("Funciona: Yosys 0.71");
        assertThat(panel.resultLine().getToolTipText()).isEqualTo("Yosys 0.71 (git sha1 abc)");
        assertThat(panel.resultLine().tone()).isEqualTo(StatusLabel.Tone.OK);
    }

    @Test
    void aCommandThatDoesNotRunShowsWhyInRed() {
        YosysProbe probe = probe((command, directory) -> {
            throw new IOException("error=2, No such file");
        }, true);
        YosysCommandPanel panel = panel(probe, "no-existe");

        panel.testButton().doClick();
        runWorker();

        assertThat(panel.resultLine().getText())
                .isEqualTo("No funcionó: ese comando no existe o no se puede ejecutar.")
                .doesNotContain("No such file").doesNotContain("NOT_FOUND");
        assertThat(panel.resultLine().tone()).isEqualTo(StatusLabel.Tone.PROBLEM);
    }

    @Test
    void anEmptyFieldTestsTheOneFoundOnThePathAndSaysSoWhenThereIsNone() {
        YosysProbe nothing = probe((command, directory) -> null, false);
        YosysCommandPanel panel = panel(nothing, "");

        panel.testButton().doClick();
        runWorker();

        assertThat(panel.resultLine().getText()).isEqualTo("No funcionó: No encontré Yosys");
    }

    @Test
    void anOldAnswerNeverReplacesANewerTest() {
        List<String> versions = new ArrayList<>(List.of("Yosys 1\n", "Yosys 2\n"));
        YosysProbe probe = probe(new FakeYosysLauncher((command, directory) -> versions.removeFirst()), true);
        YosysCommandPanel panel = panel(probe, "a");

        panel.testButton().doClick();
        panel.testButton().doClick();
        runWorker();

        assertThat(panel.resultLine().getText()).isEqualTo("Funciona: Yosys 2");
    }

    @Test
    void anOldYosysIsTestedAsTooOldInRedWithBothVersions() {
        YosysCommandPanel panel = panel(probe(new FakeYosysLauncher((command, directory) -> "Yosys 0.50 (git sha1 abc)\n"),
                true), "yosys-viejo");

        panel.testButton().doClick();
        runWorker();

        assertThat(panel.resultLine().getText()).isEqualTo("Tu Yosys es la 0.50; VSim necesita la 0.67 o más nueva.");
        assertThat(panel.resultLine().tone()).isEqualTo(StatusLabel.Tone.PROBLEM);
        Messages.initialize(Locale.ENGLISH);
        YosysCommandPanel english = panel(probe(new FakeYosysLauncher((command, directory) -> "Yosys 0.50\n"), true),
                "yosys-viejo");
        english.testButton().doClick();
        runWorker();
        assertThat(english.resultLine().getText()).isEqualTo("Your Yosys is 0.50; VSim needs 0.67 or newer.");
    }

    @Test
    void theTextTheEditsLeaveIsEmptyWhenBlankAndTheCommandOtherwise() {
        YosysCommandPanel panel = panel(probe((command, directory) -> null, true), "");

        assertThat(panel.typedCommand()).isEmpty();
        panel.field().setText("  docker run yosys ");
        assertThat(panel.typedCommand()).contains("docker run yosys");
    }
}
