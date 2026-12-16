package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.EditMachineCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.library.TemplatesExtension;
import cl.almejo.vsim.ui.library.PlaceDefinitionTool;
import cl.almejo.vsim.ui.machine.convert.ConversionAssistant;
import cl.almejo.vsim.ui.tools.TestToolContext;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.AbstractButton;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.geom.Point2D;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Where «Convertir a circuito…» starts (decision 5 of hitos 5–7): one action in Lógica, the machine tab's top bar and
 * palette, the piece's right-click menu; off with its reason elsewhere, while testing and with errors; «Crear» puts the
 * component and one piece in the circuit in one undo step.
 */
class MachineConvertEntriesTest {

    private static final String CONVERT = "Convertir a circuito…";

    @TempDir
    Path directory;

    private final List<ConversionAssistant> opened = new ArrayList<>();

    private MachineConvertEntries entriesOf(EditorView view) {
        MachineConvertEntries entries = MachineConvertEntries.of(view).orElseThrow();
        entries.openWith((parent, assistant) -> opened.add(assistant), Background.inline());
        return entries;
    }

    private static JMenuItem logicItem(EditorView view) {
        JMenu logic = view.menu(MenuId.LOGIC);
        return Arrays.stream(logic.getMenuComponents()).filter(JMenuItem.class::isInstance)
                .map(JMenuItem.class::cast).filter(item -> CONVERT.equals(item.getText())).findFirst().orElseThrow();
    }

    @Test
    void inAMachineTabLogicaThePaletteAndTheTopBarOfferIt() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            MachineConvertEntries entries = entriesOf(fixture.view);

            assertThat(logicItem(fixture.view).isEnabled()).isTrue();
            assertThat(logicItem(fixture.view).getAction()).isSameAs(entries.action());
            assertThat(buttons(fixture.mode.palette())).contains(CONVERT);
        }
    }

    /** The editor of the circuit the machine tab belongs to, as the window would bring it to the front. */
    private static EditorView circuitViewOf(MachineViewFixture fixture) {
        EditorView circuitView = new EditorView(fixture.document, fixture.view.services(), NO_WINDOW);
        return circuitView;
    }

    @Test
    void creatingAddsNothingYetAndArmsPlacingTheCircuitWhereTheUserClicks() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            EditorView circuitView = circuitViewOf(fixture);
            MachineConvertEntries entries = entriesOf(circuitView);
            circuitView.selection().select(
                    new ElementId(MachineFixtures.copies(fixture.document).getFirst()));
            int definitions = fixture.document.document().definitions().size();
            int parts = fixture.document.document().components().size();

            logicItem(circuitView).doClick();
            ConversionAssistant assistant = opened.getFirst();
            assistant.show(ConversionAssistant.Step.CREATE);
            assistant.create();

            assertThat(fixture.document.document().definitions()).hasSize(definitions);
            assertThat(fixture.document.document().components()).hasSize(parts);
            assertThat(circuitView.canvas().tool()).isInstanceOfSatisfying(PlaceDefinitionTool.class, tool -> {
                assertThat(tool.bundle().root().name()).isEqualTo("Detector 11 · circuito");
                assertThat(tool.bundle().root().id()).startsWith("circuito-");
            });
            assertThat(circuitView.canvas().gesturePhrase()).contains("«Detector 11 · circuito»").contains("Esc");
            assertThat(entries.reason()).isEmpty();

            try (TestToolContext context = new TestToolContext(fixture.document)) {
                ((PlaceDefinitionTool) circuitView.canvas().tool())
                        .mousePressed(context, TestToolContext.at(70, 90));
            }

            assertThat(fixture.document.document().definitions()).hasSize(definitions + 1);
            assertThat(fixture.document.document().components()).hasSize(parts + 1);
            assertThat(fixture.document.document().components().getLast().position())
                    .isEqualTo(new GridPoint(70, 90));

            fixture.document.history().undo();

            assertThat(fixture.document.document().definitions()).hasSize(definitions);
            assertThat(fixture.document.document().components()).hasSize(parts);
            circuitView.dispose();
        }
    }

    /** A window whose «show the circuit» brings to the front the editor of the circuit it is given. */
    private static final class ShowingWindow implements WindowCommands {
        private EditorView circuitView;
        private int shown;

        @Override public void newDocument() { }
        @Override public void open() { }
        @Override public void save() { }
        @Override public void saveAs() { }
        @Override public void closeWindow() { }
        @Override public void exit() { }

        @Override
        public Optional<EditorView> showPlace(OpenDocument document, Optional<String> definitionId,
                                              Optional<String> contextPath) {
            shown++;
            return Optional.ofNullable(circuitView);
        }
    }

    @Test
    void fromTheMachinesTabCreatingShowsTheCircuitsEditorAndArmsPlacingThere() {
        ShowingWindow window = new ShowingWindow();
        try (MachineViewFixture fixture = new MachineViewFixture(directory, extensions -> extensions, window)) {
            window.circuitView = new EditorView(fixture.document, fixture.view.services(), window);
            entriesOf(fixture.view);
            int definitions = fixture.document.document().definitions().size();

            logicItem(fixture.view).doClick();
            opened.getFirst().show(ConversionAssistant.Step.CREATE);
            opened.getFirst().create();

            assertThat(window.shown).as("the circuit's tab was brought to the front").isEqualTo(1);
            assertThat(window.circuitView.canvas().tool()).isInstanceOfSatisfying(PlaceDefinitionTool.class,
                    tool -> assertThat(tool.bundle().root().name()).isEqualTo("Detector 11 · circuito"));
            assertThat(window.circuitView.canvas().gesturePhrase()).contains("Detector 11 · circuito")
                    .contains("Esc");
            assertThat(fixture.view.canvas().tool()).as("not in the machine's own tab")
                    .isNotInstanceOf(PlaceDefinitionTool.class);
            assertThat(fixture.document.document().definitions()).hasSize(definitions);

            try (TestToolContext context = new TestToolContext(fixture.document)) {
                ((PlaceDefinitionTool) window.circuitView.canvas().tool())
                        .mousePressed(context, TestToolContext.at(70, 90));
            }

            assertThat(fixture.document.document().definitions()).hasSize(definitions + 1);
            assertThat(fixture.document.history().undoDescription()).contains("command.convertMachine");
            window.circuitView.dispose();
        }
    }

    private static void saveTests(MachineViewFixture fixture, List<MachineTest> tests) {
        StateMachine machine = fixture.document.document().definition(MachineFixtures.DEFINITION_ID)
                .flatMap(ComponentDefinition::machine).orElseThrow();
        fixture.document.execute(new EditMachineCommand(MachineFixtures.DEFINITION_ID, machine.withTests(tests)));
    }

    private static List<MachineTest> testsOf(MachineViewFixture fixture) {
        return fixture.document.document().definition(MachineFixtures.DEFINITION_ID)
                .flatMap(ComponentDefinition::machine).orElseThrow().tests();
    }

    private ConversionAssistant armedCreation(MachineViewFixture fixture, EditorView circuitView) {
        circuitView.selection().select(new ElementId(MachineFixtures.copies(fixture.document).getFirst()));
        logicItem(circuitView).doClick();
        opened.getFirst().show(ConversionAssistant.Step.CREATE);
        opened.getFirst().create();
        return opened.getFirst();
    }

    @Test
    void placingTheCircuitMakesTheTestsThatCompareWithNothingCompareWithItInOneUndoStep() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            EditorView circuitView = circuitViewOf(fixture);
            entriesOf(circuitView);
            saveTests(fixture, List.of(MachineTest.empty("p1", "Uno", 2),
                    MachineTest.empty("p2", "Dos", 2).withCompareWith(Optional.of("otro")),
                    MachineTest.empty("p3", "Tres", 2)));
            armedCreation(fixture, circuitView);
            String circuitId = ((PlaceDefinitionTool) circuitView.canvas().tool()).bundle().root().id();
            int undoSteps = fixture.document.history().undoDescription().isPresent() ? 1 : 0;

            try (TestToolContext context = new TestToolContext(fixture.document)) {
                ((PlaceDefinitionTool) circuitView.canvas().tool())
                        .mousePressed(context, TestToolContext.at(70, 90));
            }

            assertThat(testsOf(fixture)).extracting(test -> test.compareWith().orElse("-"))
                    .containsExactly(circuitId, "otro", circuitId);
            assertThat(fixture.document.history().undoDescription()).contains("command.convertMachine");

            fixture.document.history().undo();

            assertThat(testsOf(fixture)).extracting(test -> test.compareWith().orElse("-"))
                    .containsExactly("-", "otro", "-");
            assertThat(undoSteps).isEqualTo(1);
            circuitView.dispose();
        }
    }

    @Test
    void aMachineChangedBetweenCreateAndTheClickIsNotPlacedFromItsOldDiagram() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            EditorView circuitView = circuitViewOf(fixture);
            entriesOf(circuitView);
            saveTests(fixture, List.of(MachineTest.empty("p1", "Uno", 2)));
            armedCreation(fixture, circuitView);
            int definitions = fixture.document.document().definitions().size();
            StateMachine changed = fixture.document.document().definition(MachineFixtures.DEFINITION_ID)
                    .flatMap(ComponentDefinition::machine).orElseThrow().withInitialStateId(Optional.of("s1"));
            // as the AI would, after «Crear» and before the click
            fixture.document.execute(new EditMachineCommand(MachineFixtures.DEFINITION_ID, changed));

            try (TestToolContext context = new TestToolContext(fixture.document)) {
                ((PlaceDefinitionTool) circuitView.canvas().tool())
                        .mousePressed(context, TestToolContext.at(70, 90));
                assertThat(context.notices).containsExactly(Messages.text("machine.convert.stale"));
            }

            assertThat(fixture.document.document().definitions()).hasSize(definitions);
            assertThat(testsOf(fixture)).extracting(test -> test.compareWith().isPresent()).containsExactly(false);
            circuitView.dispose();
        }
    }

    @Test
    void aSecondCopyPlacedWithShiftIsNotRefusedAsStaleByTheFirstPlacingsOwnEdit() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            EditorView circuitView = circuitViewOf(fixture);
            entriesOf(circuitView);
            saveTests(fixture, List.of(MachineTest.empty("p1", "Uno", 2)));
            armedCreation(fixture, circuitView);
            PlaceDefinitionTool tool = (PlaceDefinitionTool) circuitView.canvas().tool();
            String circuitId = tool.bundle().root().id();

            try (TestToolContext context = new TestToolContext(fixture.document)) {
                tool.mousePressed(context, TestToolContext.withModifiers(70, 90, true, false));
                tool.mousePressed(context, TestToolContext.withModifiers(90, 90, true, false));
                assertThat(context.notices).as("no refusal for our own edit").isEmpty();
            }

            assertThat(testsOf(fixture)).extracting(test -> test.compareWith().orElse("-"))
                    .containsExactly(circuitId);
            assertThat(fixture.document.document().components().stream()
                    .filter(component -> component.typeId().equals(SubcircuitTypes.typeIdOf(circuitId))).count())
                    .as("both copies placed").isEqualTo(2);
            circuitView.dispose();
        }
    }

    @Test
    void cancellingThePlacingLeavesTheTestsAsTheyWere() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            EditorView circuitView = circuitViewOf(fixture);
            entriesOf(circuitView);
            saveTests(fixture, List.of(MachineTest.empty("p1", "Uno", 2)));
            armedCreation(fixture, circuitView);

            circuitView.useDefaultToolOnEveryPane();

            assertThat(testsOf(fixture)).extracting(test -> test.compareWith().isPresent()).containsExactly(false);
            circuitView.dispose();
        }
    }

    @Test
    void aMachineWithoutTestsIsPlacedAsBefore() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            EditorView circuitView = circuitViewOf(fixture);
            entriesOf(circuitView);
            armedCreation(fixture, circuitView);

            try (TestToolContext context = new TestToolContext(fixture.document)) {
                ((PlaceDefinitionTool) circuitView.canvas().tool())
                        .mousePressed(context, TestToolContext.at(70, 90));
            }

            assertThat(testsOf(fixture)).isEmpty();
            circuitView.dispose();
        }
    }

    @Test
    void endingWithoutPlacingSaysNothingWasAddedAndLeavesTheCircuitAlone() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            EditorView circuitView = circuitViewOf(fixture);
            entriesOf(circuitView);
            circuitView.selection().select(
                    new ElementId(MachineFixtures.copies(fixture.document).getFirst()));
            int definitions = fixture.document.document().definitions().size();
            logicItem(circuitView).doClick();
            opened.getFirst().show(ConversionAssistant.Step.CREATE);
            opened.getFirst().create();

            circuitView.useDefaultToolOnEveryPane(); // Esc, a right click or another tool all end here

            assertThat(circuitView.statusBar().text()).contains("No se agregó «Detector 11 · circuito»")
                    .contains("vuelve a convertir");
            assertThat(fixture.document.document().definitions()).hasSize(definitions);
            circuitView.dispose();
        }
    }

    @Test
    void theAssistantsWorkGetsARegistryThatNeverReadsTheDocument() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            entriesOf(fixture.view);
            String machineType = SubcircuitTypes.typeIdOf(MachineFixtures.DEFINITION_ID);
            assertThat(fixture.document.registry().find(machineType)).isPresent();

            logicItem(fixture.view).doClick();

            assertThat(opened.getFirst().model().registry().find(machineType))
                    .as("the document's registry is EDT-only; the work runs on the worker").isEmpty();
        }
    }

    @Test
    void aMachineChangedWhileTheAssistantWasOpenIsNotConvertedFromItsOldDiagram() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            entriesOf(fixture.view);
            logicItem(fixture.view).doClick();
            ConversionAssistant assistant = opened.getFirst();
            int definitions = fixture.document.document().definitions().size();
            StateMachine changed = fixture.document.document().definition(MachineFixtures.DEFINITION_ID)
                    .flatMap(ComponentDefinition::machine).orElseThrow().withInitialStateId(Optional.of("s1"));
            // as the AI would, while the assistant is open
            fixture.document.execute(new EditMachineCommand(MachineFixtures.DEFINITION_ID, changed));

            assistant.show(ConversionAssistant.Step.CREATE);
            assistant.create();

            assertThat(fixture.document.document().definitions()).hasSize(definitions);
            assertThat(fixture.view.statusBar().text()).contains(Messages.text("machine.convert.stale"));
        }
    }

    @Test
    void whileTheMachineIsTestedItIsOffWithItsReason() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            entriesOf(fixture.view);

            fixture.mode.startTest();

            assertThat(logicItem(fixture.view).isEnabled()).isFalse();
            assertThat(logicItem(fixture.view).getToolTipText()).contains(Messages.text("machine.convert.testing"));
        }
    }

    @Test
    void aMachineWithErrorsIsOffAndSaysWhich() {
        try (MachineViewFixture fixture = new MachineViewFixture(directory)) {
            entriesOf(fixture.view);
            ComponentDefinition definition = fixture.document.document().definition(MachineFixtures.DEFINITION_ID)
                    .orElseThrow();
            StateMachine withoutInitial = definition.machine().orElseThrow().withInitialStateId(Optional.empty());

            fixture.document.execute(new EditMachineCommand(MachineFixtures.DEFINITION_ID, withoutInitial));

            assertThat(logicItem(fixture.view).isEnabled()).isFalse();
            assertThat(logicItem(fixture.view).getToolTipText()).contains("La máquina tiene errores: "
                    + Messages.text("machine.convert.blocked.noInitialState"));
        }
    }

    @Test
    void inACircuitItConvertsTheOneMachinePieceChosenAndIsOnItsRightClickMenu() {
        AppPreferences preferences = AppPreferences.inMemory();
        preferences.setLibraryDirectory(Optional.of(directory.resolve("library")));
        ComponentLibrary library = new ComponentLibrary();
        Messages.initialize(Messages.SPANISH);
        try (LibraryService service = new LibraryService(preferences, library, StandardComponentTypes.registry(),
                Runnable::run); OpenDocument document = MachineFixtures.circuitWithGeneratedMachines(1)) {
            EditorServices services = new EditorServices(PainterRegistry.standard(),
                    new Appearance(ColorScheme.LIGHT), preferences, library, List.of(new TemplatesExtension(service,
                    new QuietLibraryDialogs()),
                    new MachineModeExtension((snapshot, instancePath) -> Optional.empty())));
            EditorView view = new EditorView(document, services, NO_WINDOW);
            try {
                entriesOf(view);
                assertThat(logicItem(view).isEnabled()).isFalse();
                assertThat(logicItem(view).getToolTipText()).contains(Messages.text("machine.convert.enterFirst"));

                Component piece = document.document().component(
                        new ElementId(MachineFixtures.copies(document).getFirst())).orElseThrow();
                view.selection().select(piece.id());

                assertThat(logicItem(view).isEnabled()).isTrue();
                JPopupMenu menu = view.contextMenu(Optional.of(piece), new Point2D.Double());
                assertThat(Arrays.stream(menu.getComponents()).filter(JMenuItem.class::isInstance)
                        .map(item -> ((JMenuItem) item).getText())).contains(CONVERT);
            } finally {
                view.dispose();
            }
        }
    }

    private static List<String> buttons(java.awt.Container container) {
        return Arrays.stream(container.getComponents()).filter(AbstractButton.class::isInstance)
                .map(button -> ((AbstractButton) button).getText()).toList();
    }
}
