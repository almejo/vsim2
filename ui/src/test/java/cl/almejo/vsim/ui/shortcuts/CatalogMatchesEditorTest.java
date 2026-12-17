package cl.almejo.vsim.ui.shortcuts;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import cl.almejo.vsim.ui.window.LeftColumn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static org.assertj.core.api.Assertions.assertThat;

/** The catalog defaults are the strokes the editor really binds today (they are the same keys, in two places). */
class CatalogMatchesEditorTest {

    /** Defaults of actions an extension registers (M6.1-B's two advances); that front's own test checks the stroke. */
    private static final Set<String> REGISTERED_BY_EXTENSIONS = Set.of("simulation.advance",
            "simulation.advanceToClockEdge", "simulation.advanceClockCycle", "edit.tidyWires", "edit.tidyWiresOptions",
            "edit.frameSelection", "edit.wiresFollow", "edit.find", "edit.findNext", "edit.findPrevious",
            "edit.quickInsert",
            "view.snap", "file.print", "edit.copyCapture", "view.presentationMode", "help.findAction", "view.lens",
            "simulation.rewind", "simulation.rewindToClockEdge", "simulation.rewindClockCycle",
            "simulation.advanceToWireChange", "simulation.rewindToWireChange");

    private OpenDocument openDocument;
    private EditorView view;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        view = new EditorView(openDocument, PainterRegistry.standard(), ColorScheme.LIGHT, NO_WINDOW);
    }

    @AfterEach
    void close() {
        view.dispose();
        openDocument.close();
    }

    private Map<String, Action> windowActions() {
        Map<String, Action> actions = new HashMap<>();
        actions.put("file.new", view.actions().newDocument());
        actions.put("file.open", view.actions().open());
        actions.put("file.save", view.actions().save());
        actions.put("file.saveAs", view.actions().saveAs());
        actions.put("window.closeTab", view.actions().closeTab());
        actions.put("window.closeWindow", view.actions().closeWindow());
        actions.put("window.newEmptyTab", view.actions().newEmptyTab());
        actions.put("window.reopenClosedTab", view.actions().reopenClosedTab());
        actions.put("window.newWindow", view.actions().newWindowWithCircuit());
        actions.put("window.nextTab", view.actions().nextTab());
        actions.put("window.previousTab", view.actions().previousTab());
        actions.put("file.exit", view.actions().exit());
        actions.put("edit.undo", view.actions().undo());
        actions.put("edit.redo", view.actions().redo());
        actions.put("edit.cut", view.selectionActions().cut());
        actions.put("edit.copy", view.selectionActions().copy());
        actions.put("edit.paste", view.selectionActions().paste());
        actions.put("edit.duplicate", view.selectionActions().duplicate());
        actions.put("edit.selectAll", view.selectionActions().selectAll());
        actions.put("view.circuitTree", view.leftColumn().toggleAction(LeftColumn.Section.CIRCUIT));
        actions.put("view.palette", view.leftColumn().toggleAction(LeftColumn.Section.PALETTE));
        actions.put("view.properties", view.inspectorToggleAction(InspectorPanel.PROPERTIES));
        actions.put("view.problems", view.inspectorToggleAction(InspectorPanel.PROBLEMS));
        actions.put("view.notes", view.inspectorToggleAction(InspectorPanel.NOTES));
        actions.put("view.memoryMap", view.inspectorToggleAction(InspectorPanel.MEMORY_MAP));
        actions.put("view.zoomIn", view.actions().zoomIn());
        actions.put("view.zoomOut", view.actions().zoomOut());
        actions.put("view.zoomReset", view.actions().zoomReset());
        actions.put("simulation.startOrPause", view.actions().startOrPause());
        actions.put("simulation.playBackward", view.actions().playBackward());
        actions.put("simulation.restart", view.actions().restart());
        actions.put("simulation.step", view.actions().step());
        return actions;
    }

    private Map<String, Action> canvasActions() {
        Map<String, Action> actions = new HashMap<>();
        actions.put("edit.delete", view.actions().delete());
        actions.put("edit.rotateClockwise", view.actions().rotateClockwise());
        actions.put("edit.rotateCounterClockwise", view.actions().rotateCounterClockwise());
        actions.put("edit.mirrorHorizontal", view.actions().mirrorHorizontal());
        actions.put("edit.mirrorVertical", view.actions().mirrorVertical());
        actions.put("edit.label", view.labelFeatures().actions().editLabel());
        actions.putAll(view.actions().moveActions());
        actions.put("view.zoomTool", view.actions().zoomTool());
        actions.put("view.zoomToFit", view.actions().zoomToFit());
        actions.put("view.zoomToSelection", view.actions().zoomToSelection());
        actions.put("view.nextProblem", view.problems().nextProblem());
        actions.put("view.previousProblem", view.problems().previousProblem());
        return actions;
    }

    @Test
    void everyWindowDefaultIsTheAcceleratorOfItsAction() {
        Map<String, Action> actions = windowActions();
        for (ShortcutEntry entry : ShortcutCatalog.entries()) {
            if (entry.scope() == Scope.WINDOW && entry.defaultStroke().isPresent()
                    && !REGISTERED_BY_EXTENSIONS.contains(entry.id())) {
                assertThat(actions).as("an action for " + entry.id()).containsKey(entry.id());
                assertThat(Optional.ofNullable((KeyStroke) actions.get(entry.id()).getValue(Action.ACCELERATOR_KEY)))
                        .as(entry.id()).isEqualTo(entry.defaultStroke());
            }
        }
    }

    @Test
    void everyCanvasDefaultIsBoundOnTheCanvasToItsAction() {
        Map<String, Action> actions = canvasActions();
        JComponent canvas = view.canvas();
        for (ShortcutEntry entry : ShortcutCatalog.entries()) {
            if (entry.scope() == Scope.CANVAS && entry.defaultStroke().isPresent()
                    && !REGISTERED_BY_EXTENSIONS.contains(entry.id())) {
                assertThat(actions).as("an action for " + entry.id()).containsKey(entry.id());
                Object name = canvas.getInputMap(JComponent.WHEN_FOCUSED).get(entry.defaultStroke().get());
                assertThat(name).as("binding of " + entry.id()).isNotNull();
                assertThat(canvas.getActionMap().get(name)).as(entry.id()).isSameAs(actions.get(entry.id()));
            }
        }
    }

    /** The editor's accelerators written out: the editor reads its defaults from the catalog, so this is the proof. */
    @Test
    void theAcceleratorsOfTheEditorAreTheseLiteralKeys() {
        int ctrl = InputEvent.CTRL_DOWN_MASK;
        int shift = InputEvent.SHIFT_DOWN_MASK;
        int alt = InputEvent.ALT_DOWN_MASK;
        Map<String, KeyStroke> expected = new java.util.TreeMap<>(Map.ofEntries(
                Map.entry("file.new", KeyStroke.getKeyStroke(KeyEvent.VK_N, ctrl)),
                Map.entry("file.open", KeyStroke.getKeyStroke(KeyEvent.VK_O, ctrl)),
                Map.entry("file.save", KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl)),
                Map.entry("file.saveAs", KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl | shift)),
                Map.entry("window.closeTab", KeyStroke.getKeyStroke(KeyEvent.VK_W, ctrl)),
                Map.entry("window.closeWindow", KeyStroke.getKeyStroke(KeyEvent.VK_W, ctrl | shift)),
                Map.entry("window.newEmptyTab", KeyStroke.getKeyStroke(KeyEvent.VK_T, ctrl)),
                Map.entry("window.reopenClosedTab", KeyStroke.getKeyStroke(KeyEvent.VK_T, ctrl | shift)),
                Map.entry("window.newWindow", KeyStroke.getKeyStroke(KeyEvent.VK_N, ctrl | shift)),
                Map.entry("window.nextTab", KeyStroke.getKeyStroke(KeyEvent.VK_TAB, ctrl)),
                Map.entry("window.previousTab", KeyStroke.getKeyStroke(KeyEvent.VK_TAB, ctrl | shift)),
                Map.entry("file.exit", KeyStroke.getKeyStroke(KeyEvent.VK_Q, ctrl)),
                Map.entry("edit.undo", KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl)),
                Map.entry("edit.redo", KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl | shift)),
                Map.entry("edit.cut", KeyStroke.getKeyStroke(KeyEvent.VK_X, ctrl)),
                Map.entry("edit.copy", KeyStroke.getKeyStroke(KeyEvent.VK_C, ctrl)),
                Map.entry("edit.paste", KeyStroke.getKeyStroke(KeyEvent.VK_V, ctrl)),
                Map.entry("edit.duplicate", KeyStroke.getKeyStroke(KeyEvent.VK_D, ctrl)),
                Map.entry("edit.selectAll", KeyStroke.getKeyStroke(KeyEvent.VK_A, ctrl)),
                Map.entry("view.circuitTree", KeyStroke.getKeyStroke(KeyEvent.VK_1, alt)),
                Map.entry("view.palette", KeyStroke.getKeyStroke(KeyEvent.VK_2, alt)),
                Map.entry("view.properties", KeyStroke.getKeyStroke(KeyEvent.VK_3, alt)),
                Map.entry("view.problems", KeyStroke.getKeyStroke(KeyEvent.VK_4, alt)),
                Map.entry("view.notes", KeyStroke.getKeyStroke(KeyEvent.VK_5, alt)),
                Map.entry("view.memoryMap", KeyStroke.getKeyStroke(KeyEvent.VK_6, alt)),
                Map.entry("view.zoomIn", KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, ctrl)),
                Map.entry("view.zoomOut", KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, ctrl)),
                Map.entry("view.zoomReset", KeyStroke.getKeyStroke(KeyEvent.VK_0, ctrl)),
                Map.entry("simulation.startOrPause", KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0)),
                Map.entry("simulation.playBackward", KeyStroke.getKeyStroke(KeyEvent.VK_F5, shift)),
                Map.entry("simulation.restart", KeyStroke.getKeyStroke(KeyEvent.VK_F5, ctrl)),
                Map.entry("simulation.step", KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0))));

        Map<String, Action> actions = windowActions();

        assertThat(actions.keySet()).containsExactlyInAnyOrderElementsOf(expected.keySet());
        expected.forEach((id, stroke) -> assertThat(actions.get(id).getValue(Action.ACCELERATOR_KEY)).as(id)
                .isEqualTo(stroke));
    }

    @Test
    void theCatalogGivesTheDefaultOfAnIdAndFailsLoudlyOtherwise() {
        assertThat(ShortcutCatalog.defaultStroke("simulation.step"))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ShortcutCatalog.defaultStroke("no.such.id"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no.such.id");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> ShortcutCatalog.defaultStroke("file.preferences"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("file.preferences");
    }
}
