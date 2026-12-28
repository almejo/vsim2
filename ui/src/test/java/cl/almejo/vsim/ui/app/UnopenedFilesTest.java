package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.session.SessionStore;
import cl.almejo.vsim.ui.session.StartupSequence;
import cl.almejo.vsim.ui.session.TabState;
import cl.almejo.vsim.ui.session.WindowSession;
import cl.almejo.vsim.ui.session.WindowState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JPanel;
import java.awt.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The one message about what the start could not open: over VSim's window, never before it. */
class UnopenedFilesTest {

    private record Shown(Component owner, String title, String message, String details) {
    }

    @TempDir
    Path folder;

    private final List<String> events = new ArrayList<>();
    private final List<Shown> shown = new ArrayList<>();
    private final List<Component> windows = new ArrayList<>();
    private final UnopenedFiles notice = new UnopenedFiles((owner, title, message, details) -> {
        events.add("notice");
        shown.add(new Shown(owner, title, message, details));
    });

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private StartupSequence.Plan planOfASavedSession(String... names) {
        SessionStore store = new SessionStore(AppPreferences.inMemory());
        ViewState view = new ViewState(1, 0, 0);
        List<TabState> tabs = List.of(names).stream().map(name -> TabState.main(folder.resolve(name), view)).toList();
        store.save(List.of(new WindowSession(new WindowState(0, 0, 960, 1080, false, view), tabs, 0, List.of())));
        return StartupSequence.plan(List.of(), true, store.load(), List.of(), Files::isRegularFile);
    }

    private void openWindow(String name) {
        events.add(name);
        windows.add(new JPanel());
    }

    private void start(Runnable openings) {
        StartupSteps.run(openings, () -> !windows.isEmpty(), () -> openWindow("empty window"), () -> { },
                () -> events.add("autosave"), () -> notice.showOver(windows.stream().findFirst()));
    }

    @Test
    void aSessionWhoseFilesAreGoneOpensAnEmptyWindowAndThenTellsOverIt() {
        start(() -> notice.missingFromSession(
                planOfASavedSession("uno.vsim", "dos.vsim").missing().stream().map(Path::toString).toList()));

        assertThat(events).containsExactly("empty window", "autosave", "notice");
        assertThat(shown).singleElement().satisfies(one -> {
            assertThat(one.owner()).isSameAs(windows.get(0));
            assertThat(one.message()).contains("última sesión").contains(folder.resolve("uno.vsim").toString())
                    .contains(folder.resolve("dos.vsim").toString());
            assertThat(one.title()).isEqualTo("No se pudieron abrir algunos archivos");
        });
    }

    @Test
    void theFilesThatExistStillOpenAndTheNoticeGoesOverTheirWindow() throws IOException {
        Files.writeString(folder.resolve("esta.vsim"), "{}");
        StartupSequence.Plan plan = planOfASavedSession("esta.vsim", "borrado.vsim");
        start(() -> {
            notice.missingFromSession(plan.missing().stream().map(Path::toString).toList());
            plan.openings().forEach(opening -> openWindow("circuit"));
        });

        assertThat(events).containsExactly("circuit", "autosave", "notice");
        assertThat(shown).singleElement().satisfies(one -> {
            assertThat(one.owner()).isSameAs(windows.get(0));
            assertThat(one.message()).contains("borrado.vsim").doesNotContain("esta.vsim");
            assertThat(one.title()).isEqualTo("No se pudo abrir el archivo");
        });
    }

    @Test
    void theNoticeIsShownEvenWhenTheOpeningsFail() {
        try {
            start(() -> {
                notice.missingFromSession(List.of("uno.vsim"));
                throw new IllegalStateException("no plan");
            });
        } catch (IllegalStateException expected) {
            events.add("rethrown");
        }

        assertThat(events).containsExactly("empty window", "autosave", "notice", "rethrown");
    }

    @Test
    void commandLineFilesThatAreNotThereGoToTheListAndTheOthersOpen() throws IOException {
        Path present = Files.writeString(folder.resolve("esta.vsim"), "{}");
        CommandLineFiles commandLine = new CommandLineFiles(
                List.of(present, folder.resolve("no-existe.vsim"), folder.resolve("tampoco.vsim")), List.of("mal\0o"));

        assertThat(commandLine.existing()).containsExactly(present);
        notice.missingFromCommandLine(commandLine.missing());
        notice.showOver(Optional.of(new JPanel()));
        assertThat(shown).singleElement().satisfies(one -> assertThat(one.message()).contains("no-existe.vsim")
                .contains("tampoco.vsim").contains("mal").doesNotContain("esta.vsim").doesNotContain("sesión"));
    }

    @Test
    void everythingThatDidNotOpenComesInOneMessage() {
        notice.missingFromSession(List.of("uno.vsim"));
        notice.missingFromCommandLine(List.of("no-existe.vsim"));
        notice.unreadable(new FileProblem("«roto.vsim» está dañado", "technical"));

        notice.showOver(Optional.of(new JPanel()));

        assertThat(shown).singleElement().satisfies(one -> {
            assertThat(one.message()).contains("uno.vsim").contains("no-existe.vsim")
                    .contains("«roto.vsim» está dañado");
            assertThat(one.details()).isEqualTo("technical");
            assertThat(one.title()).isEqualTo("No se pudieron abrir algunos archivos");
        });
    }

    @Test
    void nothingIsShownWhenEverythingOpened() {
        notice.missingFromSession(List.of());
        notice.showOver(Optional.of(new JPanel()));

        assertThat(shown).isEmpty();
    }

    @Test
    void theNoticeSpeaksTheLanguageOfTheInterface() {
        Messages.initialize(Locale.ENGLISH);
        notice.missingFromSession(List.of("one.vsim"));
        notice.showOver(Optional.of(new JPanel()));

        assertThat(shown).singleElement().satisfies(one -> assertThat(one.message()).contains("last session"));
    }
}
