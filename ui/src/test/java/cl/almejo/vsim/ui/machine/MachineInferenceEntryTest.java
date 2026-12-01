package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;

import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.library.PlaceDefinitionTool;
import cl.almejo.vsim.ui.tools.TestToolContext;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.WindowCommands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JMenuItem;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static cl.almejo.vsim.ui.UiTestSupport.itemsDeep;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** Lógica ▸ «¿Qué máquina es?»: the sentences of what stops it, the dialog's model, and the creation as one step. */
class MachineInferenceEntryTest {

    /** Records the answers and lets the test press «Crear la máquina». */
    private static final class RecordingScreen implements MachineInferenceEntry.Screen {
        private final List<List<String>> refusals = new ArrayList<>();
        private final List<MachineInferenceModel> offers = new ArrayList<>();
        private Runnable create = () -> { };

        @Override
        public void refuse(EditorView view, List<String> sentences) {
            refusals.add(sentences);
        }

        @Override
        public void offer(EditorView view, MachineInferenceModel model, Runnable pressCreate) {
            offers.add(model);
            create = pressCreate;
        }
    }

    /** A window that records the tabs entered. */
    private static final class RecordingWindow implements WindowCommands {
        private final List<String> entered = new ArrayList<>();

        @Override public void newDocument() { }
        @Override public void open() { }
        @Override public void save() { }
        @Override public void saveAs() { }
        @Override public void closeWindow() { }
        @Override public void exit() { }

        @Override
        public void enter(OpenDocument document, String definitionId, Optional<String> contextPath,
                          Optional<cl.almejo.vsim.ui.canvas.ViewState> from) {
            entered.add(definitionId);
        }
    }

    private final RecordingScreen screen = new RecordingScreen();
    private final RecordingWindow window = new RecordingWindow();
    private final List<Runnable> workerQueue = new ArrayList<>();
    private OpenDocument openDocument;
    private EditorView view;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        // the worker keeps the work until the test runs it: nothing is read before then, and then it is off the click
        Background background = new Background(workerQueue::add, Runnable::run);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(), List.of(new MachineModeExtension(screen,
                background)));
        view = new EditorView(openDocument, services, window);
    }

    @AfterEach
    void close() {
        view.dispose();
        openDocument.close();
    }

    private Action action() {
        return view.shortcutActions().get("tools.inferMachine");
    }

    private void ask() {
        action().actionPerformed(null);
        workerQueue.forEach(Runnable::run);
        workerQueue.clear();
    }

    @Test
    void theItemIsInLogicSearchableAndEnabledInACircuit() {
        JMenuItem item = itemsDeep(view.menu(MenuId.LOGIC)).stream()
                .filter(candidate -> "¿Qué máquina es?".equals(candidate.getText())).findFirst().orElseThrow();

        assertThat(item.getAction()).isSameAs(action());
        assertThat(item.getClientProperty(Actions.SEARCH_TERMS)).asString().contains("deducir");
        assertThat(action().isEnabled()).isTrue();
    }

    @Test
    void aMachinesTabDisablesItWithTheReasonForPartsAndWires() {
        OpenDocument circuit = MachineFixtures.circuitWithGeneratedMachines(1);
        OpenDocument machinePlace = circuit.openBody(MachineFixtures.DEFINITION_ID,
                Optional.of(MachineFixtures.copies(circuit).getFirst()));
        EditorView machineView = new EditorView(machinePlace, view.services(), window);
        try {
            Action inside = machineView.shortcutActions().get("tools.inferMachine");

            assertThat(inside.isEnabled()).isFalse();
            assertThat(inside.getValue(Action.SHORT_DESCRIPTION)).isNotNull();
        } finally {
            machineView.dispose();
            machinePlace.close();
            circuit.close();
        }
    }

    @Test
    void theReadingRunsOnTheWorkerAndTheClickOnlyQueuesIt() {
        InferenceFixtures.twoBitCounter(openDocument);

        action().actionPerformed(null);

        assertThat(workerQueue).hasSize(1);
        assertThat(screen.offers).isEmpty();
        workerQueue.forEach(Runnable::run);
        assertThat(screen.offers).hasSize(1);
    }

    @Test
    void gatesWithoutAFlipFlopAreRefusedWithAFriendlySentenceAndNothingIsCreated() {
        InferenceFixtures.noFlipFlop(openDocument);

        ask();

        assertThat(screen.offers).isEmpty();
        assertThat(screen.refusals).hasSize(1);
        assertThat(screen.refusals.getFirst()).singleElement().asString().contains("no tiene flip-flops");
        assertThat(openDocument.document().definitions()).isEmpty();
    }

    @Test
    void aPartWithItsOwnStateIsNamedByItsVisibleNameNotItsTypeId() {
        InferenceFixtures.twoBitCounter(openDocument).withARegister();

        ask();

        assertThat(screen.refusals.getFirst()).anySatisfy(sentence -> assertThat(sentence)
                .contains("Registro").doesNotContain("register"));
    }

    @Test
    void theSelectionIsWhatIsRead() {
        InferenceFixtures fixtures = InferenceFixtures.twoBitCounter(openDocument);
        Set<ElementId> gatesOnly = Set.copyOf(openDocument.document().components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.XOR))
                .map(cl.almejo.vsim.core.document.Component::id).toList());
        assertThat(fixtures.ids()).hasSizeGreaterThan(gatesOnly.size());
        view.selection().set(gatesOnly);

        ask();

        assertThat(screen.refusals).hasSize(1);
        assertThat(screen.refusals.getFirst().getFirst()).contains("no tiene flip-flops");
    }

    @Test
    void aMachineIsOfferedForACircuitThatIsOne() {
        InferenceFixtures.twoBitCounter(openDocument);

        ask();

        assertThat(screen.refusals).isEmpty();
        assertThat(screen.offers).singleElement().satisfies(model ->
                assertThat(model.machine().states()).hasSize(4));
    }

    @Test
    void creatingLeavesTheCircuitAloneAndArmsPlacingTheMachineWhereTheUserClicks() {
        InferenceFixtures.twoBitCounter(openDocument);
        int partsBefore = openDocument.document().components().size();
        ask();
        screen.offers.getFirst().setOutputName("A", "Alto");

        screen.create.run();

        assertThat(openDocument.document().definitions()).isEmpty();
        assertThat(openDocument.document().components()).hasSize(partsBefore);
        assertThat(view.canvas().tool()).isInstanceOfSatisfying(PlaceDefinitionTool.class, tool -> {
            assertThat(tool.bundle().root().isMachine()).isTrue();
            assertThat(tool.bundle().root().machine().orElseThrow().outputNames()).containsExactly("Alto", "B");
        });
        assertThat(view.canvas().gesturePhrase()).contains("Esc");

        try (TestToolContext context = new TestToolContext(openDocument)) {
            ((PlaceDefinitionTool) view.canvas().tool()).mousePressed(context, TestToolContext.at(80, 60));
            assertThat(context.entered).as("its tab opens, as when the machine was put by itself").isNotNull();
            assertThat(context.entered.typeId()).isEqualTo(openDocument.document().components().getLast().typeId());
        }
        assertThat(openDocument.history().undoDescription()).contains("command.inferMachine");

        assertThat(openDocument.document().definitions()).hasSize(1);
        assertThat(openDocument.document().components()).hasSize(partsBefore + 1);
        assertThat(openDocument.document().components().getLast().position()).isEqualTo(new GridPoint(80, 60));

        openDocument.history().undo();

        assertThat(openDocument.document().definitions()).as("no orphan definition").isEmpty();
        assertThat(openDocument.document().components()).hasSize(partsBefore);
        assertThat(openDocument.history().canUndo()).as("it was one step").isFalse();
    }

    @Test
    void escapeSaysTheMachineWasNotCreatedAndLeavesTheCircuitAlone() {
        InferenceFixtures.twoBitCounter(openDocument);
        ask();
        screen.create.run();

        view.useDefaultToolOnEveryPane();

        assertThat(view.statusBar().text()).contains("No se creó").contains("¿Qué máquina es?");

        assertThat(openDocument.document().definitions()).isEmpty();
    }

    @Test
    void replacingTheSelectionStillEntersTheNewMachinesTab() {
        InferenceFixtures.twoBitCounter(openDocument);
        ask();
        screen.offers.getFirst().setReplaceSelection(true);

        screen.create.run();

        assertThat(window.entered).singleElement()
                .isEqualTo(openDocument.document().definitions().iterator().next().id());
    }

    @Test
    void replacingTheSelectionTakesItOutAndPutsThePieceInTheSameUndoStep() {
        InferenceFixtures fixtures = InferenceFixtures.twoBitCounter(openDocument);
        Set<ElementId> before = fixtures.ids();
        ask();
        screen.offers.getFirst().setReplaceSelection(true);

        screen.create.run();

        assertThat(openDocument.document().components()).hasSize(1);
        assertThat(openDocument.document().wires()).isEmpty();

        openDocument.history().undo();

        assertThat(fixtures.ids()).isEqualTo(before);
        assertThat(openDocument.document().definitions()).isEmpty();
        assertThat(openDocument.history().canUndo()).isFalse();
    }

    @Test
    void theWorkerReadsUserComponentsFromTheCopyNeverThroughTheDocumentsRegistry() {
        InferenceFixtures.twoBitCounter(openDocument);
        openDocument.execute(new PutDefinitionsCommand(List.of(
                MachineDefinitions.regenerated(MachineFixtures.definition(MachineFixtures.detector())))));
        place(openDocument, SubcircuitTypes.typeIdOf(MachineFixtures.DEFINITION_ID), 200, 200, Map.of());
        AtomicInteger liveLookups = new AtomicInteger();
        openDocument.registry().addResolver(typeId -> {
            liveLookups.incrementAndGet();
            return Optional.empty();
        });
        action().actionPerformed(null);
        openDocument.document().removeDefinition(MachineFixtures.DEFINITION_ID);
        liveLookups.set(0); // what the editor looked up itself on the change above

        workerQueue.forEach(Runnable::run);

        assertThat(liveLookups).as("the document's registry is EDT-only").hasValue(0);
        assertThat(screen.refusals).singleElement().asString().contains("guarda su propio estado");
    }

    @Test
    void aMachinePieceIsNamedByItsNameNotItsTypeId() {
        InferenceFixtures.twoBitCounter(openDocument);
        openDocument.execute(new PutDefinitionsCommand(List.of(
                MachineDefinitions.regenerated(MachineFixtures.definition(MachineFixtures.detector())))));
        place(openDocument, SubcircuitTypes.typeIdOf(MachineFixtures.DEFINITION_ID), 200, 200, Map.of());

        ask();

        assertThat(screen.refusals.getFirst()).singleElement().asString().contains("Detector 11")
                .doesNotContain("machine:");
    }

    @Test
    void aFailureShowsAFixedSentenceNeverTheInternalMessage() {
        // a machine without its pins: the reading throws («has no INPUT pin x»)
        openDocument.execute(new PutDefinitionsCommand(List.of(MachineFixtures.definition(MachineFixtures.detector()))));
        place(openDocument, SubcircuitTypes.typeIdOf(MachineFixtures.DEFINITION_ID), 0, 0, Map.of());

        ask();

        assertThat(screen.refusals.getFirst()).containsExactly("No se pudo leer la máquina.");
    }
}
