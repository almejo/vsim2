package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.command.EditMachineCommand;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.library.LibraryService;
import cl.almejo.vsim.ui.library.TemplatesExtension;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.panels.PropertiesPanel;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.WindowCommands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.AbstractButton;
import javax.swing.JLabel;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A machine's piece in Propiedades (hito 3): its machine's name first, then Etiqueta, then a read-only summary of what
 * is changed inside (pins, states, type, edge) with «Entrar ↘ para cambiarlas», and «Editar descripción…» last.
 */
class MachinePieceRowsTest {

    @TempDir
    Path directory;

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final ComponentLibrary library = new ComponentLibrary();
    private final List<String> entered = new ArrayList<>();
    private LibraryService service;
    private OpenDocument document;
    private EditorView view;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        preferences.setLibraryDirectory(Optional.of(directory.resolve("library")));
        service = new LibraryService(preferences, library, StandardComponentTypes.registry(), Runnable::run);
        document = MachineFixtures.circuitWithGeneratedMachines(2);
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                preferences, library, List.of(new TemplatesExtension(service, new QuietLibraryDialogs()),
                new MachineModeExtension((snapshot, instancePath) -> Optional.empty())));
        view = new EditorView(document, services, recordingEntries());
        view.setSize(1200, 800);
        view.doLayout();
    }

    @AfterEach
    void close() {
        view.dispose();
        service.close();
        document.close();
    }

    private WindowCommands recordingEntries() {
        return new WindowCommands() {
            @Override public void newDocument() { }
            @Override public void open() { }
            @Override public void save() { }
            @Override public void saveAs() { }
            @Override public void closeWindow() { }
            @Override public void exit() { }
            @Override public void enter(OpenDocument place, String definitionId, Optional<String> contextPath,
                                        Optional<ViewState> from) {
                entered.add(definitionId + " @ " + contextPath.orElse(""));
            }
        };
    }

    private void selectCopy(int index) {
        view.selection().select(new ElementId(MachineFixtures.copies(document).get(index)));
    }

    /** The texts of Propiedades from «Nombre de la máquina» on: captions, values, section headers and buttons. */
    private List<String> texts() {
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : view.labelFeatures().properties().getComponents()) {
            if (child instanceof JLabel label && label.getText() != null) {
                texts.add(label.getText());
            } else if (child instanceof AbstractButton button) {
                texts.add(button.getText());
            } else if (child.getClass().getSimpleName().equals("SectionHeader")) {
                texts.add(child.getAccessibleContext().getAccessibleName());
            }
        }
        return texts.subList(texts.indexOf(Messages.text("machine.piece.name")), texts.size());
    }

    @Test
    void thePiecesRowsGoNameLabelSummaryEnterAndTheDescriptionLast() {
        selectCopy(0);

        assertThat(texts()).containsExactly(
                "Nombre de la máquina", "Etiqueta",
                "De la máquina (se cambia adentro)",
                "Entradas", "x",
                "Salidas", "Z",
                "Estados", "3 · inicial S0",
                "Tipo", "Moore",
                "Flanco", "Bajada (como los flip-flops)",
                "Pruebas", "ninguna",
                "Entrar ↘ para cambiarlas",
                "Editar descripción…");
    }

    @Test
    void entrarOpensTheMachinesTabAtThatCopy() {
        selectCopy(1);

        button(Messages.text("machine.piece.enter")).doClick();

        assertThat(entered).containsExactly(MachineFixtures.DEFINITION_ID + " @ "
                + MachineFixtures.copies(document).get(1));
    }

    @Test
    void theSummaryFollowsAnEditMadeInsideTheMachine() {
        selectCopy(0);
        StateMachine machine = MachineFixtures.detector();

        document.execute(new EditMachineCommand(MachineFixtures.DEFINITION_ID, machine
                .withStates(append(machine.states(), new MachineState("s3", "S3", new DiagramPoint(0, 160),
                        List.of())))
                .withEdge(StateMachine.EDGE_RISING)));

        assertThat(texts()).contains("4 · inicial S0", "Subida");
    }

    @Test
    void theTestsRowSaysHowTheyDoAndFollowsAnEditMadeInsideTheMachine() {
        selectCopy(0);
        MachineTest failing = MachineTests.withExpected(MachineTests.withInput(
                MachineTest.empty("p1", "Prueba 1", 1), 0, "x", true), 0, "Z", LogicValue.ONE);

        document.execute(new EditMachineCommand(MachineFixtures.DEFINITION_ID,
                MachineFixtures.detector().withTests(List.of(failing, failing.withId("p2")))));

        assertThat(texts()).contains("Pruebas", "2 pruebas: 2 fallan ✗");
    }

    @Test
    void inputsAsABusSayWhichNameIsEachBit() {
        StateMachine machine = MachineFixtures.detector().withPinNames(List.of("x", "y"), List.of("Z"));

        assertThat(MachinePieceRows.inputsText(machine.withBus(true, false))).isEqualTo("in[1:0] = x·0 y·1");
        assertThat(MachinePieceRows.inputsText(machine)).isEqualTo("x, y");
        assertThat(MachinePieceRows.outputsText(machine.withBus(false, true))).isEqualTo("out[0] = Z·0");
        assertThat(MachinePieceRows.inputsText(machine.withPinNames(List.of(), List.of("Z")).withBus(true, true)))
                .isEqualTo("—");
    }

    @Test
    void aMachineWithoutInitialStateSaysOnlyHowManyStates() {
        StateMachine machine = MachineFixtures.detector().withInitialStateId(Optional.empty());

        assertThat(MachinePieceRows.statesText(machine)).isEqualTo("3");
    }

    private AbstractButton button(String text) {
        for (java.awt.Component child : view.labelFeatures().properties().getComponents()) {
            if (child instanceof AbstractButton button && text.equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("no button " + text);
    }

    private static <T> List<T> append(List<T> list, T element) {
        List<T> longer = new ArrayList<>(list);
        longer.add(element);
        return longer;
    }

    @Test
    void rebuildingTheRowsOfAComparingPieceRunsItsComparisonOnceAndTheLatestLabelGetsTheAnswer() {
        ComponentDefinition detector = document.document().definition(MachineFixtures.DEFINITION_ID).orElseThrow();
        document.document().putDefinition(MachineTestsStandingsTest.differentDetector());
        document.document().putDefinition(MachineDefinitions.edited(detector,
                MachineTestsStandingsTest.comparingWithTheDifferentDetector()));
        Deque<Runnable> worker = new ArrayDeque<>();
        Deque<Runnable> editor = new ArrayDeque<>();
        MachinePieceRows pieceRows = new MachinePieceRows(document, component -> { }, worker::add, editor::add);
        Component piece = document.document().component(new ElementId(MachineFixtures.copies(document).getFirst()))
                .orElseThrow();

        pieceRows.addRows(piece, new RecordingRows());
        RecordingRows latest = new RecordingRows();
        pieceRows.addRows(piece, latest);

        assertThat(worker).as("the second build asks the same: no second run").hasSize(1);
        while (!worker.isEmpty() || !editor.isEmpty()) {
            (worker.isEmpty() ? editor : worker).poll().run();
        }
        assertThat(latest.labels.get(Messages.text("machine.tests.row")).getText())
                .isEqualTo("2 pruebas: 1 pasa ✓, 1 falla ✗");
    }

    @Test
    void aMachinePieceInsideABodyComparesWithTheDefinitionsOfTheWholeCircuit() {
        ComponentDefinition detector = document.document().definition(MachineFixtures.DEFINITION_ID).orElseThrow();
        ComponentDefinition comparing = MachineDefinitions.edited(detector,
                MachineTestsStandingsTest.comparingWithTheDifferentDetector());
        Component inner = new Component(new ElementId("c1"), SubcircuitTypes.typeIdOf(MachineFixtures.DEFINITION_ID),
                new GridPoint(0, 0), Rotation.R0, Map.of(), "");
        ComponentDefinition outer = new ComponentDefinition("outer", "Outer", "", new GridSize(6, 4), List.of(),
                new CircuitFragment(List.of(inner), List.of(), List.of()), Optional.empty(), 1, Optional.empty());
        document.document().putDefinition(MachineTestsStandingsTest.differentDetector());
        document.document().putDefinition(comparing);
        document.document().putDefinition(outer);
        Component outerPiece = UiTestSupport.place(document, SubcircuitTypes.typeIdOf("outer"), 60, 0, Map.of());
        OpenDocument body = document.openBody("outer", Optional.of(outerPiece.id().value()));
        Deque<Runnable> worker = new ArrayDeque<>();
        Deque<Runnable> editor = new ArrayDeque<>();
        MachinePieceRows pieceRows = new MachinePieceRows(body, component -> { }, worker::add, editor::add);
        RecordingRows rows = new RecordingRows();

        pieceRows.addRows(body.document().component(new ElementId("c1")).orElseThrow(), rows);
        while (!worker.isEmpty() || !editor.isEmpty()) {
            (worker.isEmpty() ? editor : worker).poll().run();
        }

        assertThat(rows.labels.get(Messages.text("machine.tests.row")).getText())
                .as("the same verdict as in the machine's own tab").isEqualTo("2 pruebas: 1 pasa ✓, 1 falla ✗");
        body.close();
    }

    /** Rows that keep each caption's label text. */
    private static final class RecordingRows implements PropertiesPanel.Rows {

        private final Map<String, JLabel> labels = new HashMap<>();

        @Override
        public void add(String caption, java.awt.Component editor) {
            if (editor instanceof JLabel label) {
                labels.put(caption, label);
            }
        }

        @Override
        public void addWide(java.awt.Component content) {
            // the button is not read here
        }
    }
}
