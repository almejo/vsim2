package cl.almejo.vsim.ui.library;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.io.LibraryProblem;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static org.assertj.core.api.Assertions.assertThat;

class LibraryProblemsTest {

    @TempDir
    Path directory;

    private TemplateFixture fixture;
    /** What the library's watcher hands over, for the test's thread to run: a view is never changed by two threads. */
    private final Queue<Runnable> handedOver = new ConcurrentLinkedQueue<>();

    @BeforeEach
    void create() {
        fixture = new TemplateFixture(directory.resolve("library"),
                OpenDocument.createEmpty(StandardComponentTypes.registry()), handedOver::add);
    }

    @AfterEach
    void close() {
        fixture.close();
    }

    @Test
    void everyKindOfProblemHasAText() {
        Path file = Path.of("library", "roto.vsimcomponent.json");
        assertThat(LibraryProblemText.describe(new LibraryProblem(file, LibraryProblem.Kind.INVALID,
                Optional.of(CircuitFormatException.Reason.INVALID_JSON), "line 1")))
                .isEqualTo("roto.vsimcomponent.json no es un componente válido: el archivo no es JSON válido.\n"
                        + "Detalle técnico: line 1");
        assertThat(LibraryProblemText.describe(new LibraryProblem(file, LibraryProblem.Kind.INVALID,
                Optional.of(CircuitFormatException.Reason.EMPTY_FILE), "")))
                .isEqualTo("roto.vsimcomponent.json no es un componente válido: el archivo está vacío.");
        assertThat(LibraryProblemText.describe(new LibraryProblem(file, LibraryProblem.Kind.INVALID,
                Optional.of(CircuitFormatException.Reason.NOT_VSIM_FILE), "not a VSim circuit")))
                .isEqualTo("roto.vsimcomponent.json no es un componente válido: este archivo no es de VSim.");
        assertThat(LibraryProblemText.describe(new LibraryProblem(file, LibraryProblem.Kind.INVALID,
                Optional.of(CircuitFormatException.Reason.INVALID_SYMBOL_PATH), "missing or excessive path data")))
                .doesNotContain("appearance.path")
                .contains("Detalle técnico: missing or excessive path data");
        assertThat(LibraryProblemText.describe(new LibraryProblem(file, LibraryProblem.Kind.DUPLICATE_ID,
                Optional.empty(), "inverter")))
                .isEqualTo("roto.vsimcomponent.json repite el id «inverter» de otro archivo");
        assertThat(LibraryProblemText.describe(new LibraryProblem(file, LibraryProblem.Kind.UNREADABLE,
                Optional.empty(), "Is a directory")))
                .isEqualTo("No se pudo leer roto.vsimcomponent.json.\nDetalle técnico: Is a directory");
        Path gone = Path.of("home", "user", "library");
        assertThat(LibraryProblemText.describe(LibraryProblem.directoryGone(gone)))
                .isEqualTo("La carpeta de Mis componentes " + gone + " ya no existe: VSim volverá a seguir sus cambios"
                        + " cuando vuelva a existir");
    }

    @Test
    void aDrawingVSimCannotReadHasAPlainText() {
        Path file = Path.of("library", "dibujo.vsimcomponent.json");
        assertThat(LibraryProblemText.describe(new LibraryProblem(file, LibraryProblem.Kind.UNSUPPORTED_DRAWING,
                Optional.empty(), "Dibujo"))).isEqualTo("dibujo.vsimcomponent.json: el dibujo de «Dibujo» usa un"
                + " trazo que VSim no puede leer; se muestra la caja por omisión");
    }

    @Test
    void aGoneLibraryFolderIsDescribedInEnglishToo() {
        Path gone = Path.of("home", "user", "library");
        Messages.initialize(Locale.ENGLISH);
        try {
            assertThat(LibraryProblemText.describe(LibraryProblem.directoryGone(gone)))
                    .isEqualTo("The My components folder " + gone
                    + " no longer exists: VSim will follow its changes again"
                            + " once it is back");
        } finally {
            Messages.initialize(Messages.SPANISH);
        }
    }

    @Test
    void libraryProblemsAppearInTheProblemsTab() throws Exception {
        Path library = directory.resolve("library");
        Files.createDirectories(library);
        Files.writeString(library.resolve("roto.vsimcomponent.json"), "{ not json");

        fixture.service.reload();

        assertThat(fixture.view.problems().libraryProblems()).singleElement().asString()
                .startsWith("roto.vsimcomponent.json no es un componente válido");

        Files.delete(library.resolve("roto.vsimcomponent.json"));
        fixture.service.reload();

        assertThat(fixture.view.problems().libraryProblems()).isEmpty();
    }

    /** Ruling P3: a missing library folder is listed, but the header does not count it as a file. */
    @Test
    void aMissingLibraryFolderIsNotCountedAsAFile() throws Exception {
        Path library = directory.resolve("library");
        fixture.service.start();
        try {
            Files.delete(library);

            LibraryWatcherTest.eventually(() -> {
                runWhatWasHandedOver();
                return !fixture.view.problems().libraryProblems().isEmpty();
            });

            assertThat(fixture.view.problems().libraryProblems()).singleElement().asString()
                    .startsWith("La carpeta de Mis componentes");
            assertThat(fixture.view.problems().libraryProblemsHeader()).isEqualTo("Mis componentes");
        } finally {
            fixture.service.close();
        }
    }

    private void runWhatWasHandedOver() {
        for (Runnable next = handedOver.poll(); next != null; next = handedOver.poll()) {
            next.run();
        }
    }

    @Test
    void aBrokenFileWhoseComponentWasSavedElsewhereCanBeDeleted() throws Exception {
        Path library = directory.resolve("library");
        Files.createDirectories(library);
        Files.writeString(library.resolve("inverter.vsimcomponent.json"), "{ not json");
        fixture.service.reload();
        assertThat(fixture.view.problems().libraryProblems()).singleElement().asString()
                .doesNotContain("se puede borrar");

        // The broken file is never overwritten: the component goes to inverter-2.vsimcomponent.json.
        fixture.service.save(new DefinitionBundle(ExampleDefinitions.inverter(), List.of()));

        assertThat(fixture.view.problems().libraryProblems()).singleElement().asString()
                .startsWith("inverter.vsimcomponent.json no es un componente válido")
                .endsWith("(Mis componentes ya tiene «Inversor» en otro archivo: este se puede borrar)");
        assertThat(library.resolve("inverter-2.vsimcomponent.json")).isRegularFile();
    }

    @Test
    void disposingTheFeaturesLeavesNoListener() {
        EditorView secondView = new EditorView(fixture.openDocument, fixture.services(), NO_WINDOW);
        ComponentLibrary library = fixture.library;
        int libraryListeners = library.listenerCount();
        int problemsListeners = fixture.service.problemsListenerCount();
        int documentListeners = fixture.openDocument.changeListenerCount();

        TemplateFeatures second = TemplateFeatures.install(secondView, fixture.service, new FakeLibraryDialogs());
        assertThat(library.listenerCount()).isGreaterThan(libraryListeners);
        assertThat(fixture.service.problemsListenerCount()).isGreaterThan(problemsListeners);
        assertThat(fixture.openDocument.changeListenerCount()).isGreaterThan(documentListeners);

        second.dispose();

        assertThat(library.listenerCount()).isEqualTo(libraryListeners);
        assertThat(fixture.service.problemsListenerCount()).isEqualTo(problemsListeners);
        assertThat(fixture.openDocument.changeListenerCount()).isEqualTo(documentListeners);
        secondView.dispose();
    }
}
