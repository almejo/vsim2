package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.command.Command;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.logic.CircuitGenerator;
import cl.almejo.vsim.core.logic.GeneratedCircuit;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.core.logic.Minimizer;
import cl.almejo.vsim.core.logic.TableCircuits;
import cl.almejo.vsim.core.logic.TruthTableSpec;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.library.PlaceDefinitionTool;
import cl.almejo.vsim.ui.tools.FloatingSelectionTool;
import cl.almejo.vsim.ui.tools.TestToolContext;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ViewCreationTargetTest {

    private record Opened(String name, Command creation, String notice) {
    }

    private final List<Opened> opened = new ArrayList<>();
    private final WindowCommands window = new WindowCommands() {
        @Override public void newDocument() { }
        @Override public void open() { }
        @Override public void save() { }
        @Override public void saveAs() { }
        @Override public void closeWindow() { }
        @Override public void exit() { }

        @Override
        public void openNewCircuit(String name, Command creation, String notice) {
            opened.add(new Opened(name, creation, notice));
        }
    };

    @TempDir
    Path libraryDirectory;
    private OpenDocument openDocument;
    private LibraryService service;
    private EditorView view;
    private ViewCreationTarget target;

    @BeforeEach
    void create() {
        AppPreferences preferences = AppPreferences.inMemory();
        preferences.setLibraryDirectory(Optional.of(libraryDirectory));
        ComponentLibrary library = new ComponentLibrary();
        service = new LibraryService(preferences, library, StandardComponentTypes.registry(), Runnable::run);
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        view = new EditorView(openDocument, new EditorServices(PainterRegistry.standard(),
                new Appearance(ColorScheme.LIGHT), preferences, library, List.of()), window);
        target = new ViewCreationTarget(view, service);
    }

    @AfterEach
    void close() {
        view.dispose();
        openDocument.close();
        service.close();
    }

    private static GeneratedCircuit bcd() {
        TruthTableSpec spec = KarnaughModelTest.bcd();
        Minimization minimization = Minimizer.minimize(spec, Minimization.Form.SUM_OF_PRODUCTS);
        return CircuitGenerator.generate(spec, minimization, GeneratorOptions.DEFAULTS,
                StandardComponentTypes.registry());
    }

    @Test
    void aNewCircuitIsOneUndoStepOfANewWindow() {
        GeneratedCircuit circuit = bcd();
        target.openNewCircuit("BCD", circuit.fragment(), "✓ El circuito cumple la tabla.");

        assertThat(opened).singleElement().satisfies(window -> {
            assertThat(window.name()).isEqualTo("BCD");
            assertThat(window.notice()).isEqualTo("✓ El circuito cumple la tabla.");
        });
        OpenDocument created = OpenDocument.createEmpty(StandardComponentTypes.registry());
        try {
            created.execute(opened.getFirst().creation());
            CircuitDocument document = created.document();
            assertThat(document.components()).hasSize(circuit.fragment().components().size());
            assertThat(document.frames()).hasSize(1);
            created.history().undo();
            assertThat(document.isEmpty()).isTrue();
            assertThat(created.history().canUndo()).isFalse();
        } finally {
            created.close();
        }
    }

    @Test
    void insertingFloatsTheFragmentOnTheCanvas() {
        GeneratedCircuit circuit = bcd();
        target.insertFloating(circuit.fragment());
        assertThat(view.canvas().tool()).isInstanceOfSatisfying(FloatingSelectionTool.class,
                tool -> assertThat(tool.fragment()).isSameAs(circuit.fragment()));
        assertThat(openDocument.document().isEmpty()).as("nothing is added until the user drops it").isTrue();
    }

    @Test
    void theComponentIsWrittenToTheLibraryAndItsNameIsTakenFromThenOn() throws Exception {
        GeneratedCircuit circuit = bcd();
        DefinitionBundle bundle = TableCircuits.component(KarnaughModelTest.bcd(), circuit.fragment(), "bcd", "BCD",
                StandardComponentTypes.registry());
        assertThat(target.takenComponentNames()).isEmpty();

        assertThat(target.saveComponent(bundle)).isEmpty();

        assertThat(service.library().find("bcd")).isPresent();
        assertThat(Files.list(libraryDirectory).toList()).hasSize(1);
        assertThat(target.takenComponentNames()).containsExactly("BCD");
        assertThat(target.takenComponentIds()).containsExactly("bcd");
    }

    @Test
    void placingAComponentLeavesTheEditorPlacingItAndOneClickAddsDefinitionAndPieceInOneUndoStep() throws Exception {
        DefinitionBundle bundle = TableCircuits.component(KarnaughModelTest.bcd(), bcd().fragment(), "bcd", "BCD",
                StandardComponentTypes.registry());

        target.placeComponent(bundle);

        assertThat(view.canvas().tool()).isInstanceOfSatisfying(PlaceDefinitionTool.class,
                tool -> assertThat(tool.bundle().root().id()).isEqualTo("bcd"));
        assertThat(view.canvas().gesturePhrase()).contains("«BCD»").contains("Esc");
        assertThat(openDocument.document().definitions()).isEmpty();
        try (TestToolContext context = new TestToolContext(openDocument)) {
            ((PlaceDefinitionTool) view.canvas().tool()).mousePressed(context, TestToolContext.at(70, 90));
        }
        assertThat(openDocument.document().definitions()).extracting(definition -> definition.id())
                .containsExactly("bcd");
        assertThat(openDocument.document().components()).hasSize(1);
        openDocument.history().undo();
        assertThat(openDocument.document().definitions()).isEmpty();
        assertThat(openDocument.document().components()).isEmpty();
        assertThat(service.library().find("bcd")).as("the global library is never touched").isEmpty();
        assertThat(Files.list(libraryDirectory).toList()).isEmpty();
    }

    @Test
    void escapeWhilePlacingAComponentAddsNothingAndSaysSo() {
        DefinitionBundle bundle = TableCircuits.component(KarnaughModelTest.bcd(), bcd().fragment(), "bcd", "BCD",
                StandardComponentTypes.registry());
        target.placeComponent(bundle);

        view.useDefaultToolOnEveryPane();

        assertThat(openDocument.document().definitions()).isEmpty();
        assertThat(view.statusBar().text()).contains("No se agregó «BCD»");
    }

    @Test
    void theCurrentCircuitsDefinitionsAreTakenToo() {
        DefinitionBundle bundle = TableCircuits.component(KarnaughModelTest.bcd(), bcd().fragment(), "mio", "Mío",
                StandardComponentTypes.registry());
        openDocument.execute(new PutDefinitionsCommand(bundle.all()));
        assertThat(target.takenComponentNames()).containsExactly("Mío");
        assertThat(target.takenComponentIds()).containsExactly("mio");
    }

    @Test
    void aLibraryThatCannotBeWrittenSaysWhy() throws Exception {
        Path file = libraryDirectory.resolve("not-a-directory");
        Files.writeString(file, "x");
        AppPreferences preferences = AppPreferences.inMemory();
        preferences.setLibraryDirectory(Optional.of(file));
        LibraryService broken = new LibraryService(preferences, new ComponentLibrary(),
                StandardComponentTypes.registry(), Runnable::run);
        try {
            DefinitionBundle bundle = TableCircuits.component(KarnaughModelTest.bcd(), bcd().fragment(), "bcd",
                    "BCD", StandardComponentTypes.registry());
            assertThat(new ViewCreationTarget(view, broken).saveComponent(bundle)).isPresent();
        } finally {
            broken.close();
        }
    }
}
