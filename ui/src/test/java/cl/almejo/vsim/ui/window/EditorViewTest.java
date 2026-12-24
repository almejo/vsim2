package cl.almejo.vsim.ui.window;

import cl.almejo.vsim.core.command.AddElementsCommand;
import cl.almejo.vsim.core.command.AddWireCommand;
import cl.almejo.vsim.core.command.PutDefinitionsCommand;
import cl.almejo.vsim.core.library.ExampleDefinitions;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.CanvasClicks;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.icons.Icons;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.AppearanceTestSupport;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.tools.PanTool;
import cl.almejo.vsim.ui.tools.PlaceComponentTool;
import cl.almejo.vsim.ui.tools.TestToolContext;
import cl.almejo.vsim.ui.tools.Tool;
import cl.almejo.vsim.ui.tools.WireMode;
import cl.almejo.vsim.ui.tools.ZoomTool;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.AbstractButton;
import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import java.awt.Color;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.pinAt;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static cl.almejo.vsim.ui.UiTestSupport.waitUntil;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EditorViewTest {

    private final List<String> windowCalls = new ArrayList<>();
    private final WindowCommands window = new WindowCommands() {
        @Override public void newDocument() { windowCalls.add("new"); }
        @Override public void open() { windowCalls.add("open"); }
        @Override public void save() { windowCalls.add("save"); }
        @Override public void saveAs() { windowCalls.add("saveAs"); }
        @Override public void closeWindow() { windowCalls.add("close"); }
        @Override public void exit() { windowCalls.add("exit"); }
        @Override public void newView() { windowCalls.add("newView"); }
        @Override public void newEmptyTab() { windowCalls.add("newEmptyTab"); }
        @Override public void newWindowWithCircuit() { windowCalls.add("newWindowWithCircuit"); }
        @Override public void moveGroupToNewWindow() { windowCalls.add("moveGroup"); }
        @Override public void toggleFold() { windowCalls.add("foldGroup"); }
        @Override public void nextTab() { windowCalls.add("nextTab"); }
        @Override public void previousTab() { windowCalls.add("previousTab"); }
        @Override public void closeTab() { windowCalls.add("closeTab"); }
        @Override public void closeComponents() { windowCalls.add("closeComponents"); }
        @Override public void reopenClosedTab() { windowCalls.add("reopenClosedTab"); }
        @Override public boolean hasClosedTabs() { return true; }
        @Override public void enter(OpenDocument document, String definitionId, Optional<String> contextPath,
                                    Optional<cl.almejo.vsim.ui.canvas.ViewState> from) {
            enteredDocuments.add(document);
            windowCalls.add("enter " + definitionId + " " + contextPath.orElse("-"));
        }
    };
    private final List<OpenDocument> enteredDocuments = new ArrayList<>();
    private OpenDocument openDocument;
    private EditorView view;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        view = new EditorView(openDocument, PainterRegistry.standard(), ColorScheme.LIGHT, window);
    }

    @AfterEach
    void close() {
        view.dispose();
        openDocument.close();
    }

    @Test
    void twoViewsOfOneDocumentFollowItWithTheirOwnSelection() {
        EditorView second = new EditorView(openDocument, PainterRegistry.standard(), ColorScheme.LIGHT, window);
        try {
            Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                    Map.of(StandardComponentTypes.NEGATE, true));
            assertThat(view.actions().undo().isEnabled()).isTrue();
            assertThat(second.actions().undo().isEnabled()).isTrue();
            view.canvas().selection().select(gate.id());
            assertThat(second.canvas().selection().isEmpty()).isTrue();
            perform(second.actions().undo());
            assertThat(view.canvas().selection().isEmpty()).isTrue();
            assertThat(view.actions().undo().isEnabled()).isFalse();
        } finally {
            second.dispose();
        }
    }

    @Test
    void aDisposedViewStopsFollowingTheDocument() {
        EditorView second = new EditorView(openDocument, PainterRegistry.standard(), ColorScheme.LIGHT, window);
        second.dispose();
        place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        assertThat(second.actions().undo().isEnabled()).isFalse();
        assertThat(view.actions().undo().isEnabled()).isTrue();
        second.dispose();
    }

    @Test
    void menuBarHasTheEightMenusInOrder() {
        List<String> titles = new ArrayList<>();
        for (int index = 0; index < view.menuBar().getMenuCount(); index++) {
            JMenu menu = view.menuBar().getMenu(index);
            titles.add(menu.getText());
        }
        assertThat(titles).containsExactly("Archivo", "Editar", "Ver", "Herramientas", "Simulación", "Lógica",
                "Ventana", "Ayuda");
    }

    @Test
    void menuReturnsEachMenuOfTheBarById() {
        for (MenuId id : MenuId.values()) {
            assertThat(view.menu(id)).isSameAs(view.menuBar().getMenu(id.ordinal()));
        }
        assertThat(view.menu(MenuId.WINDOW).getItemCount()).isEqualTo(12);
        assertThat(view.menu(MenuId.WINDOW).getItem(0).getAction()).isSameAs(view.actions().newEmptyTab());
        assertThat(view.menu(MenuId.WINDOW).getItem(1).getAction()).isSameAs(view.actions().newView());
    }

    @Test
    void theWindowMenuHasTheTabItemsInTheSpecsOrder() {
        String name = openDocument.circuitName();
        assertThat(texts(view.menu(MenuId.WINDOW))).containsExactly("Nueva pestaña vacía",
                "Nueva vista de «" + name + "»", "Nueva vista de «" + name + "» en otra ventana",
                "Mover el grupo a una ventana nueva", "Plegar / desplegar el grupo", "---", "Pestaña siguiente",
                "Pestaña anterior", "Cerrar pestaña", "Cerrar los componentes de este circuito",
                "Reabrir pestaña cerrada", "---");
    }

    @Test
    void reopenClosedTabFollowsTheComponentsItemAndIsFoundByOtherWords() {
        javax.swing.JMenuItem item = view.menu(MenuId.WINDOW).getItem(10);
        assertThat(item.getAction()).isSameAs(view.actions().reopenClosedTab());
        assertThat((String) item.getClientProperty(cl.almejo.vsim.ui.actions.Actions.SEARCH_TERMS))
                .contains("recuperar", "deshacer");
    }

    @Test
    void theWindowMenuOffersNewViewAndHandsItToTheWindow() {
        assertThat(view.menu(MenuId.WINDOW).getItem(1).getText())
                .isEqualTo("Nueva vista de «" + openDocument.circuitName() + "»");
        assertThat(view.actions().newView().getValue(Action.ACCELERATOR_KEY)).isNull();
        perform(view.actions().newView());
        assertThat(windowCalls).containsExactly("newView");
    }

    @Test
    void theTabActionsAreHandedToTheWindow() {
        perform(view.actions().newEmptyTab());
        perform(view.actions().newWindowWithCircuit());
        perform(view.actions().moveGroup());
        perform(view.actions().foldGroup());
        perform(view.actions().nextTab());
        perform(view.actions().previousTab());
        perform(view.actions().closeTab());
        perform(view.actions().closeComponents());
        perform(view.actions().reopenClosedTab());
        assertThat(windowCalls)
                .containsExactly("newEmptyTab", "newWindowWithCircuit", "moveGroup", "foldGroup", "nextTab",
                "previousTab", "closeTab", "closeComponents", "reopenClosedTab");
    }

    @Test
    void theInspectorDividerIsDrawnOnceTheEditorHasTabs() {
        InspectorPanel inspector = view.inspector();
        JSplitPane inspectorSplit = (JSplitPane) inspector.getParent();
        assertThat(inspector.tabCount()).isEqualTo(2); // the Properties (labels) and Problems sections
        assertThat(inspectorSplit.getDividerSize()).isPositive();
    }

    @Test
    void aNewViewOpensTheInspectorAtItsPreferredWidthWithAVisibleDivider() {
        InspectorPanel inspector = view.inspector();
        JSplitPane inspectorSplit = (JSplitPane) inspector.getParent();
        view.setSize(1280, 760);
        layoutTree(view);

        assertThat(inspector.getWidth()).isEqualTo(InspectorPanel.PREFERRED_WIDTH);
        assertThat(inspectorSplit.getDividerSize()).isGreaterThanOrEqualTo(InspectorSplit.DIVIDER_SIZE);
        assertThat(inspectorSplit.getDividerLocation()).isEqualTo(inspectorSplit.getWidth()
                - inspectorSplit.getInsets().right - inspectorSplit.getDividerSize() - InspectorPanel.PREFERRED_WIDTH);
        assertThat(view.canvas().getWidth()).isGreaterThan(InspectorPanel.PREFERRED_WIDTH);
    }

    @Test
    void showingASectionReopensAClosedInspectorAtItsWidth() {
        InspectorPanel inspector = view.inspector();
        view.setSize(1280, 760);
        layoutTree(view);
        inspector.close();
        layoutTree(view);
        assertThat(inspector.isVisible()).isFalse();

        inspector.showTab(InspectorPanel.PROBLEMS);
        layoutTree(view);

        assertThat(inspector.getWidth()).isEqualTo(InspectorPanel.PREFERRED_WIDTH);
        assertThat(inspector.selectedTab()).contains(InspectorPanel.PROBLEMS);
    }

    @Test
    void inspectorSitsNextToTheCanvasAndShowsItsSections() {
        InspectorPanel inspector = view.inspector();
        assertThat(inspector.isVisible()).isTrue();
        assertThat(inspector.tabCount()).isEqualTo(2); // the Properties and Problems sections
        assertThat(((JSplitPane) inspector.getParent()).getLeftComponent()).isSameAs(view.bottomDock());
        assertThat(view.bottomDock().getTopComponent()).isSameAs(view.canvasPanes().getParent());
        inspector.addTab("uno", "Uno", InspectorPanel.NOTES_ICON, new JLabel("1"));
        inspector.addTab("dos", "Dos", InspectorPanel.NOTES_ICON, new JLabel("2"));
        assertThat(inspector.isVisible()).isTrue();
        assertThat(inspector.tabCount()).isEqualTo(4);
        inspector.showTab("dos");
        assertThat(inspector.selectedTab()).contains("dos");
        assertThatThrownBy(() -> inspector.showTab("tres")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> inspector.addTab("uno", "Uno", InspectorPanel.NOTES_ICON, new JLabel()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theCanvasSitsInABottomDockThatStartsHiddenAndEmpty() {
        view.setSize(1280, 760);
        layoutTree(view);
        assertThat(view.bottomDock().isDockShowing()).isFalse();
        assertThat(view.bottomDock().content()).isEmpty();
        assertThat(view.canvas().getHeight()).isEqualTo(view.bottomDock().getHeight()
                - view.bottomDock().getInsets().top - view.bottomDock().getInsets().bottom);
    }

    @Test
    void undoIsDisabledUntilSomethingIsDoneAndThenNamesTheCommand() {
        Action undo = view.actions().undo();
        assertThat(undo.isEnabled()).isFalse();
        place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        assertThat(undo.isEnabled()).isTrue();
        assertThat(undo.getValue(Action.NAME)).isEqualTo("Deshacer agregar");
        perform(undo);
        assertThat(openDocument.document().isEmpty()).isTrue();
        assertThat(view.actions().redo().getValue(Action.NAME)).isEqualTo("Rehacer agregar");
    }

    @Test
    void deleteRemovesTheSelectionAsOneStep() {
        Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        assertThat(view.actions().delete().isEnabled()).isFalse();
        view.canvas().selection().select(gate.id());
        assertThat(view.actions().delete().isEnabled()).isTrue();
        perform(view.actions().delete());
        assertThat(openDocument.document().isEmpty()).isTrue();
        assertThat(openDocument.history().undoDescription()).contains("command.remove");
        assertThat(view.actions().delete().isEnabled()).isFalse();
    }

    @Test
    void rotateActionsRotateTheSelectedComponent() {
        Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        view.canvas().selection().select(gate.id());
        perform(view.actions().rotateClockwise());
        assertThat(openDocument.document().component(gate.id()).orElseThrow().rotation()).isEqualTo(Rotation.R90);
        perform(view.actions().rotateCounterClockwise());
        perform(view.actions().rotateCounterClockwise());
        assertThat(openDocument.document().component(gate.id()).orElseThrow().rotation()).isEqualTo(Rotation.R270);
    }

    @Test
    void mirrorActionsMirrorTheSelectionInOneUndoStep() {
        Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        view.canvas().selection().select(gate.id());
        perform(view.actions().mirrorHorizontal());
        assertThat(openDocument.document().component(gate.id()).orElseThrow().mirrored()).isTrue();
        assertThat(openDocument.history().undoDescription()).contains("command.mirror");
        perform(view.actions().mirrorVertical());
        Component both = openDocument.document().component(gate.id()).orElseThrow();
        assertThat(both.mirrored()).isFalse();
        assertThat(both.rotation()).isEqualTo(Rotation.R180);
        openDocument.history().undo();
        assertThat(openDocument.document().component(gate.id()).orElseThrow().mirrored()).isTrue();
        openDocument.history().undo();
        assertThat(openDocument.document().component(gate.id())).contains(gate);
    }

    @Test
    void mirrorKeysAreBoundOnTheCanvasToTheirActions() {
        var canvasKeys = view.canvas().getInputMap(JComponent.WHEN_FOCUSED);
        assertThat(canvasKeys.get(KeyStroke.getKeyStroke(KeyEvent.VK_M, 0))).isEqualTo("mirrorHorizontal");
        assertThat(canvasKeys.get(KeyStroke.getKeyStroke(KeyEvent.VK_M, InputEvent.SHIFT_DOWN_MASK)))
                .isEqualTo("mirrorVertical");
        assertThat(view.actions().mirrorHorizontal().getValue(Action.ACCELERATOR_KEY)).isNull();
    }

    @Test
    void mirrorIsDisabledNeverHiddenWithNothingSelectedAndExplainsItself() {
        assertThat(view.actions().mirrorHorizontal().isEnabled()).isFalse();
        assertThat(view.actions().mirrorVertical().isEnabled()).isFalse();
        assertThat(cl.almejo.vsim.ui.actions.Actions.disabledReason(view.actions().mirrorHorizontal()))
                .contains("Selecciona algo primero");
        assertThat(transformMenu().getItemCount()).isEqualTo(5);
    }

    @Test
    void aSelectionWithATerminalCannotBeMirroredAndTheTooltipNamesIt() {
        Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of());
        Component terminal = place(openDocument, StandardComponentTypes.TERMINAL, 20, 0, Map.of());
        view.canvas().selection().set(List.of(gate.id(), terminal.id()));
        assertThat(view.actions().mirrorHorizontal().isEnabled()).isFalse();
        assertThat(view.actions().mirrorVertical().isEnabled()).isFalse();
        assertThat(view.actions().rotateClockwise().isEnabled()).isTrue();
        assertThat(cl.almejo.vsim.ui.actions.Actions.disabledReason(view.actions().mirrorHorizontal()))
                .contains("El Terminal no se espeja: su pantalla se lee");
        perform(view.actions().mirrorHorizontal());
        assertThat(openDocument.document().component(gate.id()).orElseThrow().mirrored()).isFalse();
        view.canvas().selection().select(gate.id());
        assertThat(view.actions().mirrorHorizontal().isEnabled()).isTrue();
    }

    @Test
    void memoriesCanBeMirrored() {
        Component ram = place(openDocument, StandardComponentTypes.RAM, 0, 0, Map.of());
        view.canvas().selection().select(ram.id());
        assertThat(view.actions().mirrorHorizontal().isEnabled()).isTrue();
    }

    @Test
    void editHoldsOneSubmenuWithTheFourTurnAndMirrorItems() {
        javax.swing.JMenu submenu = transformMenu();
        assertThat(submenu.getText()).isEqualTo("Rotar y espejar");
        assertThat(texts(submenu)).containsExactly("Rotar ↻", "Rotar ↺", "---", "Espejar ↔ (izquierda y derecha)",
                "Espejar ↕ (arriba y abajo)");
        assertThat(texts(view.menu(MenuId.EDIT))).doesNotContain("Rotar ↻", "Rotar ↺");
    }

    private javax.swing.JMenu transformMenu() {
        for (java.awt.Component child : view.menu(MenuId.EDIT).getMenuComponents()) {
            if (child instanceof javax.swing.JMenu submenu && "Rotar y espejar".equals(submenu.getText())) {
                return submenu;
            }
        }
        throw new AssertionError("no «Rotar y espejar» submenu in Editar");
    }

    @Test
    void configureIsEnabledOnlyForOneComponentWithParameters() {
        Component display = place(openDocument, StandardComponentTypes.SEVEN_SEGMENTS_DISPLAY, 0, 0, Map.of());
        Component clock = place(openDocument, StandardComponentTypes.CLOCK, 20, 0, Map.of());
        view.canvas().selection().select(display.id());
        assertThat(view.actions().configure().isEnabled()).isFalse();
        view.canvas().selection().select(clock.id());
        assertThat(view.actions().configure().isEnabled()).isTrue();
        view.canvas().selection().clear();
        assertThat(view.actions().configure().isEnabled()).isFalse();
    }

    @Test
    void configureIsDisabledForAComponentWhoseParametersAreAllHidden() {
        // the Game Boy sound chip keeps only its listening controls, hidden from Configurar (the user, 2026-12-23)
        Component sound = place(openDocument, StandardComponentTypes.GAME_BOY_SOUND, 0, 0, Map.of());
        view.canvas().selection().select(sound.id());
        assertThat(view.actions().configure().isEnabled()).isFalse();
    }

    @Test
    void rotateAndDeleteAreCanvasBindingsNotGlobalAccelerators() {
        assertThat(view.actions().delete().getValue(Action.ACCELERATOR_KEY)).isNull();
        assertThat(view.actions().rotateClockwise().getValue(Action.ACCELERATOR_KEY)).isNull();
        assertThat(view.actions().rotateCounterClockwise().getValue(Action.ACCELERATOR_KEY)).isNull();
        var canvasKeys = view.canvas().getInputMap(JComponent.WHEN_FOCUSED);
        assertThat(canvasKeys.get(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0))).isEqualTo("delete");
        assertThat(canvasKeys.get(KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0))).isEqualTo("delete");
        assertThat(canvasKeys.get(KeyStroke.getKeyStroke(KeyEvent.VK_R, 0))).isEqualTo("rotateClockwise");
        assertThat(canvasKeys.get(KeyStroke.getKeyStroke(KeyEvent.VK_R, InputEvent.SHIFT_DOWN_MASK)))
                .isEqualTo("rotateCounterClockwise");
        assertThat(view.palette().getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_R, 0))).isNull();
        assertThat(view.actions().undo().getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.CTRL_DOWN_MASK));
    }

    @Test
    void selectionDrawsWiresInTheModeOfTheEditMenuReadWhenAWireStarts() {
        pinAt(view.openDocument(), 2, 2);
        Tool selection = view.canvas().tool();
        selection.mousePressed(view.canvas(), TestToolContext.at(2, 2));
        selection.mouseReleased(view.canvas(), TestToolContext.at(2, 2));
        assertThat(selection.drawsBetweenClicks()).isTrue(); // a click on a pin started a path
        selection.keyPressed(view.canvas(), KeyEvent.VK_ESCAPE, false);

        view.canvas().selectionMoves().preferences().setWireMode(WireMode.PIECES);
        selection.mousePressed(view.canvas(), TestToolContext.at(2, 2));
        selection.mouseReleased(view.canvas(), TestToolContext.at(2, 2));
        assertThat(selection.drawsBetweenClicks()).isFalse(); // a click without a drag selects the part
        assertThat(view.selection().ids()).hasSize(1);
    }

    @Test
    void escapeFromOutsideTheCanvasCancelsAPathDrawnFromSelection() {
        pinAt(view.openDocument(), 2, 2);
        Tool selection = view.canvas().tool();
        selection.mousePressed(view.canvas(), TestToolContext.at(2, 2));
        selection.mouseReleased(view.canvas(), TestToolContext.at(2, 2));
        assertThat(view.canvas().drawsBetweenClicks()).isTrue();
        view.escapeToCanvas();
        assertThat(view.canvas().drawsBetweenClicks()).isFalse();
    }

    @Test
    void aPathStartingFromSelectionEndsTheKeyboardCaptureSoItsKeysAreThePaths() {
        pinAt(view.openDocument(), 5, 5);
        CircuitCanvas canvas = view.canvas();
        canvas.setSize(800, 300);
        canvas.applyViewState(new ViewState(1, canvas.getWidth() / 16.0, canvas.getHeight() / 16.0));
        view.keyboardCapture().capture("some-part");
        CanvasClicks.click(canvas, 40, 40);
        assertThat(canvas.drawsBetweenClicks()).isTrue();
        assertThat(view.keyboardCapture().captured()).isEmpty();
    }

    @Test
    void toolButtonsAndPaletteFollowTheCanvasTool() {
        perform(view.actions().zoomTool());
        assertThat(view.canvas().tool()).isInstanceOf(ZoomTool.class);
        assertThat(toggle(view.actions().zoomTool()).isSelected()).isTrue();
        view.palette().choose(StandardComponentTypes.LED);
        assertThat(view.canvas().tool()).isInstanceOf(PlaceComponentTool.class);
        assertThat(toggle(view.actions().zoomTool()).isSelected()).isFalse();
        assertThat(toggle(view.actions().selectTool()).isSelected()).isFalse();
        perform(view.actions().panTool());
        assertThat(view.canvas().tool()).isInstanceOf(PanTool.class);
        view.palette().choose(StandardComponentTypes.LED);
        assertThat(view.canvas().tool()).isInstanceOf(PlaceComponentTool.class);
        view.canvas().useDefaultTool();
        assertThat(toggle(view.actions().selectTool()).isSelected()).isTrue();
    }

    @Test
    void saveIsEnabledOnlyWhenThereIsSomethingToSave(@TempDir Path folder) throws Exception {
        Action save = view.actions().save();
        assertThat(save.isEnabled()).as("a new, empty document").isFalse();
        place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        assertThat(save.isEnabled()).as("after an edit").isTrue();
        openDocument.save(folder.resolve("circuito.vsim"));
        assertThat(save.isEnabled()).as("just saved").isFalse();
        openDocument.history().undo();
        assertThat(save.isEnabled()).as("undone after saving").isTrue();
        openDocument.history().redo();
        assertThat(save.isEnabled()).as("back at the saved state").isFalse();
    }

    @Test
    void anUntitledDocumentWithContentCanBeSavedEvenWhenUnmodified() {
        place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        openDocument.history().markSaved(); // like an example opened as an untitled, unmodified copy
        assertThat(openDocument.isModified()).isFalse();
        assertThat(view.actions().save().isEnabled()).isTrue();
    }

    @Test
    void fileActionsAreDelegatedToTheWindow() {
        perform(view.actions().newDocument());
        perform(view.actions().open());
        perform(view.actions().save());
        perform(view.actions().saveAs());
        perform(view.actions().closeWindow());
        perform(view.actions().exit());
        assertThat(windowCalls).containsExactly("new", "open", "save", "saveAs", "close", "exit");
    }

    @Test
    void simulationButtonsFollowTheSnapshot() {
        view.actions().refreshSimulationButtons(true);
        assertThat(view.actions().start().isEnabled()).as("a selector: every button stays enabled").isTrue();
        assertThat(view.actions().pause().isEnabled()).isTrue();
        assertThat(view.actions().start().getValue(Action.SELECTED_KEY)).isEqualTo(true);
        assertThat(view.actions().pause().getValue(Action.SELECTED_KEY)).isEqualTo(false);
        assertThat(view.actions().step().isEnabled()).isFalse();
        view.actions().refreshSimulationButtons(false);
        assertThat(view.actions().start().isEnabled()).isTrue();
        assertThat(view.actions().pause().isEnabled()).isTrue();
        assertThat(view.actions().start().getValue(Action.SELECTED_KEY)).isEqualTo(false);
        assertThat(view.actions().pause().getValue(Action.SELECTED_KEY)).isEqualTo(true);
        assertThat(view.actions().step().isEnabled()).isTrue();
    }

    @Test
    void reiniciarFollowsTheTransportInTheMenuAndTheToolbarAndIsAlwaysEnabled() {
        Action restart = view.actions().restart();
        assertThat(restart.getValue(Action.NAME)).isEqualTo("Reiniciar");
        assertThat(restart.getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F5, InputEvent.CTRL_DOWN_MASK));
        assertThat(view.menu(MenuId.SIMULATION).getItem(4).getAction()).isSameAs(restart);
        List<Action> toolBarActions = new ArrayList<>();
        for (java.awt.Component child : view.toolBar().getComponents()) {
            if (child instanceof AbstractButton button) {
                toolBarActions.add(button.getAction());
            }
        }
        assertThat(toolBarActions).containsSubsequence(view.actions().playBackward(), view.actions().pause(),
                view.actions().start(), restart, view.actions().step());
        assertThat(toolBarActions.indexOf(restart)).isEqualTo(toolBarActions.indexOf(view.actions().start()) + 1);

        view.actions().refreshSimulationButtons(true);
        assertThat(restart.isEnabled()).isTrue();
        view.actions().refreshSimulationButtons(false);
        assertThat(restart.isEnabled()).isTrue();
    }

    @Test
    void iniciarOPausarFollowsPausarInTheMenuOnF5AndTogglesTheSimulation() {
        Action startOrPause = view.actions().startOrPause();
        assertThat(startOrPause.getValue(Action.NAME)).isEqualTo("Iniciar o pausar");
        assertThat(startOrPause.getValue(Action.ACCELERATOR_KEY)).isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0));
        assertThat(view.menu(MenuId.SIMULATION).getItem(1).getAction()).isSameAs(view.actions().pause());
        assertThat(view.menu(MenuId.SIMULATION).getItem(2).getAction()).isSameAs(startOrPause);

        waitUntil(() -> openDocument.latestSnapshot().running());
        view.actions().refreshSimulationButtons(true);
        startOrPause.actionPerformed(new ActionEvent(new Object(), ActionEvent.ACTION_PERFORMED, ""));
        waitUntil(() -> !openDocument.latestSnapshot().running());

        view.actions().refreshSimulationButtons(false);
        startOrPause.actionPerformed(new ActionEvent(new Object(), ActionEvent.ACTION_PERFORMED, ""));
        waitUntil(() -> openDocument.latestSnapshot().running());
    }

    @Test
    void viewWithTheOldFourBitAdderPaints() throws Exception {
        view.dispose();
        openDocument.close();
        openDocument = OpenDocument.open(Path.of("../core/src/test/resources/vsim1/4-bit-adder.json"),
                StandardComponentTypes.registry());
        view = new EditorView(openDocument, PainterRegistry.standard(), ColorScheme.LIGHT, window);
        view.setSize(1200, 800);
        layoutTree(view);
        view.canvas().centerCircuit();
        BufferedImage image = new BufferedImage(1200, 800, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        view.paint(graphics);
        graphics.dispose();
        assertThat(view.canvas().getWidth()).isGreaterThan(400);
        assertThat(image.getRGB(600, 400)).isNotZero();
    }

    @Test
    void zoomAcceptsPlusAndKeypadKeys() {
        var keys = view.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT);
        int control = InputEvent.CTRL_DOWN_MASK;
        assertThat(keys.get(KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, control))).isEqualTo("zoomIn");
        assertThat(keys.get(KeyStroke.getKeyStroke(KeyEvent.VK_ADD, control))).isEqualTo("zoomIn");
        assertThat(keys.get(KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, control | InputEvent.SHIFT_DOWN_MASK)))
                .isEqualTo("zoomIn");
        assertThat(keys.get(KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, control))).isEqualTo("zoomOut");
        assertThat(keys.get(KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD0, control))).isEqualTo("zoomReset");
        assertThat(view.getActionMap().get("zoomIn")).isSameAs(view.actions().zoomIn());
    }

    @Test
    void theStatusBarHundredPercentButtonGoesBackToOneHundredPercent() {
        view.canvas().setSize(800, 600);
        view.canvas().zoomIn();
        view.canvas().zoomIn();
        assertThat(view.canvas().viewport().zoom()).isGreaterThan(1.0);
        assertThat(view.statusBar().text()).endsWith("156 %");

        view.zoomControl().resetButton().doClick();

        assertThat(view.canvas().viewport().zoom()).isEqualTo(1.0);
        assertThat(view.statusBar().text()).endsWith("100 %");
    }

    @Test
    void theFixedStepCanBeRenamedToAnotherSizeAndKeepsF6() {
        Action step = view.actions().step();
        assertThat(step.getValue(Action.ACCELERATOR_KEY)).isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0));

        view.actions().setStepUnits(10_000);

        assertThat(view.actions().stepUnits()).isEqualTo(10_000);
        assertThat(step.getValue(Action.NAME)).isEqualTo("Avanzar 10 000 t");
        assertThat(step.getValue(Action.SHORT_DESCRIPTION)).asString()
                .startsWith("Avanza la simulación 10 000 unidades de tiempo");
        assertThat(view.menu(MenuId.SIMULATION).getItem(5).getText()).isEqualTo("Avanzar 10 000 t");
    }

    @Test
    void theSpeedSelectorFollowsAChoiceAndItsUndo() {
        int index = 0;
        while (!(view.toolBar().getComponent(index) instanceof JComboBox)) {
            index++;
        }
        JComboBox<?> speed = (JComboBox<?>) view.toolBar().getComponent(index);
        assertThat(speed.getSelectedItem()).isEqualTo(1.0);

        speed.setSelectedItem(1000.0);
        assertThat(openDocument.simulationSpeed()).isEqualTo(1000.0);
        assertThat(openDocument.isModified()).isTrue();

        openDocument.history().undo();
        assertThat(speed.getSelectedItem()).isEqualTo(1.0);
        openDocument.history().redo();
        assertThat(speed.getSelectedItem()).isEqualTo(1000.0);
    }

    @Test
    void theStepSaysHowFarItGoesAndTheSpeedSelectorExplainsItself() {
        Action step = view.actions().step();
        assertThat(step.getValue(Action.NAME)).isEqualTo("Avanzar 10 t");
        assertThat(step.getValue(Action.SHORT_DESCRIPTION)).asString()
                .startsWith("Avanza la simulación 10 unidades de tiempo");
        assertThat(view.menu(MenuId.SIMULATION).getItem(5).getText()).isEqualTo("Avanzar 10 t");

        int index = 0;
        while (!(view.toolBar().getComponent(index) instanceof JComboBox)) {
            index++;
        }
        JComboBox<?> speed = (JComboBox<?>) view.toolBar().getComponent(index);
        assertThat(speed.getToolTipText()).isEqualTo(
                "Velocidad de simulación: ×1 = 1 unidad de tiempo por milisegundo; Máxima = lo que dé el motor");
        assertThat(rendered(speed, 10.0, -1)).as("the closed combo").isEqualTo("Velocidad ×10");
        assertThat(rendered(speed, 10.0, 2)).as("the open list").isEqualTo("×10");
        assertThat(rendered(speed, 0.1, -1)).isEqualTo("Velocidad ×0,1");
        assertThat(speed.getItemCount()).isEqualTo(6);
        assertThat(speed.getItemAt(4)).as("between ×100 and Máxima").isEqualTo(1000.0);
        assertThat(rendered(speed, 1000.0, -1)).isEqualTo("Velocidad ×1.000");
        assertThat(speed.getItemAt(5)).isEqualTo(Double.POSITIVE_INFINITY);
        assertThat(rendered(speed, Double.POSITIVE_INFINITY, -1)).isEqualTo("Velocidad máxima");
        assertThat(rendered(speed, Double.POSITIVE_INFINITY, 5)).isEqualTo("Máxima");
        JLabel icon = (JLabel) view.toolBar().getComponent(index - 1);
        assertThat(icon.getIcon()).isSameAs(Icons.get("speed", Icons.MENU_SIZE));
        assertThat(icon.getToolTipText()).isEqualTo(speed.getToolTipText());
        assertThat(icon.getLabelFor()).isSameAs(speed);
        assertThat(speed.getMaximumSize()).as("the toolbar never stretches it").isEqualTo(speed.getPreferredSize());
    }

    @SuppressWarnings("unchecked")
    private static String rendered(JComboBox<?> box, Object value, int index) {
        ListCellRenderer<Object> renderer = (ListCellRenderer<Object>) box.getRenderer();
        return ((JLabel) renderer.getListCellRendererComponent(new JList<>(), value, index, false, false)).getText();
    }

    @Test
    void theStatusTimeExplainsItselfAndTheRunStatePausesAndStartsThroughTheActions() {
        waitUntil(() -> openDocument.latestSnapshot().running());
        view.statusBar().showSnapshot(openDocument.latestSnapshot());
        view.actions().refreshSimulationButtons(true);
        assertThat(statusLabelStartingWith("t = ").getToolTipText()).isEqualTo("Tiempo de simulación (unidades)");
        JLabel runState = statusLabelStartingWith("▶");
        assertThat(runState.getToolTipText()).isEqualTo("Clic: pausar");
        assertThat(runState.getCursor().getType()).isEqualTo(Cursor.HAND_CURSOR);

        clickStatusLabel(runState);
        waitUntil(() -> !openDocument.latestSnapshot().running());
        view.statusBar().showSnapshot(openDocument.latestSnapshot());
        view.actions().refreshSimulationButtons(false);
        assertThat(runState.getText()).isEqualTo("⏸ en pausa");
        assertThat(runState.getToolTipText()).isEqualTo("Clic: iniciar");

        view.actions().refreshSimulationButtons(true); // Iniciar disabled, as the toolbar shows it
        clickStatusLabel(runState);
        assertThat(openDocument.latestSnapshot().running()).isFalse();
        view.actions().refreshSimulationButtons(false);
        clickStatusLabel(runState);
        waitUntil(() -> openDocument.latestSnapshot().running());
    }

    private static void clickStatusLabel(JLabel label) {
        MouseEvent click = new MouseEvent(label, MouseEvent.MOUSE_CLICKED, 0, 0, 2, 2, 1, false, MouseEvent.BUTTON1);
        for (MouseListener listener : label.getMouseListeners()) {
            listener.mouseClicked(click);
        }
    }

    private JLabel statusLabelStartingWith(String prefix) {
        for (java.awt.Component child : view.statusBar().getComponents()) {
            if (child instanceof JLabel label && label.getText() != null && label.getText().startsWith(prefix)) {
                return label;
            }
        }
        throw new AssertionError("no status label starting with " + prefix);
    }

    private AbstractButton toggle(javax.swing.Action action) {
        for (java.awt.Component child : view.toolBar().getComponents()) {
            if (child instanceof AbstractButton button && button.getAction() == action) {
                return button;
            }
        }
        throw new AssertionError("no toolbar button for " + action.getValue(javax.swing.Action.NAME));
    }

    private static void layoutTree(java.awt.Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (java.awt.Component child : container.getComponents()) {
                layoutTree(child);
            }
        }
    }

    @Test
    void deleteRemovesAMultiSelectionAsOneStep() {
        Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        Wire wire = new Wire(openDocument.document().newWireId(), new GridPoint(0, 8), new GridPoint(6, 8));
        openDocument.execute(new AddWireCommand(wire));
        TextLabel note = new TextLabel(openDocument.document().newLabelId(), new GridPoint(0, 10), "nota");
        openDocument.execute(new AddElementsCommand(List.of(note)));
        view.canvas().selection().set(List.of(gate.id(), wire.id(), note.id()));
        perform(view.actions().delete());
        assertThat(openDocument.document().isEmpty()).isTrue();
        assertThat(view.canvas().selection().isEmpty()).isTrue();
        assertThat(openDocument.history().undoDescription()).contains("command.remove");
        openDocument.history().undo();
        assertThat(openDocument.document().elements()).hasSize(3);
    }

    @Test
    void rotateTurnsAMultiSelectionAsAGroupInOneStep() {
        Component first = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        Component second = place(openDocument, StandardComponentTypes.BUFFER, 8, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        view.canvas().selection().set(List.of(first.id(), second.id()));
        perform(view.actions().rotateClockwise());
        Component rotatedFirst = openDocument.document().component(first.id()).orElseThrow();
        Component rotatedSecond = openDocument.document().component(second.id()).orElseThrow();
        assertThat(List.of(rotatedFirst, rotatedSecond)).allSatisfy(component ->
                assertThat(component.rotation()).isEqualTo(Rotation.R90));
        assertThat(rotatedFirst.position().y()).isNotEqualTo(rotatedSecond.position().y());
        assertThat(openDocument.history().undoDescription()).contains("command.rotate");
        openDocument.history().undo();
        assertThat(openDocument.document().components()).containsExactly(first, second);
        assertThat(openDocument.history().undoDescription()).contains("command.add");
    }

    /** Review M2: a turn that changes nothing (a lone text label) adds no undo step and leaves the file clean. */
    @Test
    void rotatingOnlyATextLabelAddsNoUndoStep() {
        TextLabel label = new TextLabel(openDocument.document().newLabelId(), new GridPoint(3, 3), "nota");
        openDocument.document().add(label);
        view.canvas().selection().select(label.id());
        perform(view.actions().rotateClockwise());
        perform(view.actions().rotateCounterClockwise());
        assertThat(openDocument.document().label(label.id())).contains(label);
        assertThat(openDocument.history().canUndo()).isFalse();
        assertThat(openDocument.isModified()).isFalse();
    }

    @Test
    void rotateIsEnabledForAnySelection() {
        Wire wire = new Wire(openDocument.document().newWireId(), new GridPoint(0, 8), new GridPoint(6, 8));
        openDocument.execute(new AddWireCommand(wire));
        assertThat(view.actions().rotateClockwise().isEnabled()).isFalse();
        view.canvas().selection().select(wire.id());
        assertThat(view.actions().rotateClockwise().isEnabled()).isTrue();
        assertThat(view.actions().rotateCounterClockwise().isEnabled()).isTrue();
        view.canvas().selection().clear();
        assertThat(view.actions().rotateCounterClockwise().isEnabled()).isFalse();
    }

    @Test
    void statusBarCountsTheSelection() {
        Component first = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        Component second = place(openDocument, StandardComponentTypes.BUFFER, 8, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        view.canvas().selection().set(List.of(first.id(), second.id()));
        assertThat(view.statusBar().text()).contains("2 seleccionados");
        view.canvas().selection().clear();
        assertThat(view.statusBar().text()).doesNotContain("seleccionado");
    }

    @Test
    void editMenuOffersTheClipboardWithPlatformShortcuts() {
        JMenu edit = view.menu(MenuId.EDIT);
        List<String> texts = new ArrayList<>();
        for (int index = 0; index < edit.getItemCount(); index++) {
            if (edit.getItem(index) != null) {
                texts.add(edit.getItem(index).getText());
            }
        }
        assertThat(texts).contains("Cortar", "Copiar", "Pegar", "Duplicar", "Seleccionar todo");
        int control = InputEvent.CTRL_DOWN_MASK;
        assertThat(view.selectionActions().cut().getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_X, control));
        assertThat(view.selectionActions().copy().getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_C, control));
        assertThat(view.selectionActions().paste().getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_V, control));
        assertThat(view.selectionActions().duplicate().getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_D, control));
        assertThat(view.selectionActions().selectAll().getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_A, control));
    }

    @Test
    void contextMenuForwardsRegisteredContributors() {
        view.addContextMenuContributor((menu, target, selection, gridPosition) ->
                menu.add(new javax.swing.JMenuItem("Stub")));
        javax.swing.JPopupMenu menu = view.contextMenu(java.util.Optional.empty(), new java.awt.geom.Point2D.Double());
        List<String> texts = new ArrayList<>();
        for (java.awt.Component child : menu.getComponents()) {
            if (child instanceof javax.swing.JMenuItem item) {
                texts.add(item.getText());
            }
        }
        assertThat(texts).contains("Stub", "Pegar");
    }

    @Test
    void extensionsAreInstalledInOrderAndDisposedInReverse() {
        List<String> events = new ArrayList<>();
        EditorExtension first = target -> {
            events.add("install first " + (target.canvas() != null));
            return () -> events.add("dispose first");
        };
        EditorExtension second = target -> {
            events.add("install second");
            return () -> events.add("dispose second");
        };
        EditorServices services = EditorServices.of(PainterRegistry.standard(), ColorScheme.LIGHT)
                .withExtensions(List.of(first, second));
        EditorView extended = new EditorView(openDocument, services, window);
        assertThat(extended.services()).isSameAs(services);
        extended.dispose();
        assertThat(events).containsExactly("install first true", "install second", "dispose second", "dispose first");
    }

    @Test
    void anExtensionThatFailsToInstallUndoesTheEarlierOnesAndLeavesNoListener() {
        List<String> events = new ArrayList<>();
        Appearance appearance = new Appearance(ColorScheme.LIGHT);
        EditorExtension first = target -> {
            events.add("install first");
            return () -> events.add("dispose first");
        };
        EditorExtension failing = target -> {
            throw new IllegalStateException("broken extension");
        };
        EditorServices services = new EditorServices(PainterRegistry.standard(), appearance,
                AppPreferences.inMemory(), new ComponentLibrary(), List.of(first, failing));
        assertThatThrownBy(() -> new EditorView(openDocument, services, window))
                .isInstanceOf(IllegalStateException.class).hasMessage("broken extension");
        assertThat(events).containsExactly("install first", "dispose first");
        assertThat(appearance.listenerCount()).isZero();
    }

    @Test
    void aDisposerThatThrowsStillLetsTheOtherDisposersAndTheViewCleanUp() {
        List<String> events = new ArrayList<>();
        Appearance appearance = new Appearance(ColorScheme.LIGHT);
        EditorExtension first = target -> () -> events.add("dispose first");
        EditorExtension broken = target -> () -> {
            events.add("dispose broken");
            throw new IllegalStateException("broken disposer");
        };
        EditorExtension alsoBroken = target -> () -> {
            throw new IllegalArgumentException("also broken");
        };
        EditorExtension last = target -> () -> events.add("dispose last");
        EditorServices services = new EditorServices(PainterRegistry.standard(), appearance,
                AppPreferences.inMemory(), new ComponentLibrary(), List.of(first, broken, alsoBroken, last));
        EditorView extended = new EditorView(openDocument, services, window);

        assertThatThrownBy(extended::dispose)
                .isInstanceOf(IllegalArgumentException.class).hasMessage("also broken")
                .satisfies(exception -> assertThat(exception.getSuppressed()).hasSize(1)
                        .allSatisfy(suppressed -> assertThat(suppressed).hasMessage("broken disposer")));
        assertThat(events).containsExactly("dispose last", "dispose broken", "dispose first");
        assertThat(appearance.listenerCount()).isZero();
    }

    @Test
    void theViewRepaintsWithTheNewSchemeAndForgetsTheAppearanceWhenDisposed() {
        Appearance appearance = new Appearance(ColorScheme.LIGHT);
        EditorServices services = new EditorServices(PainterRegistry.standard(), appearance,
                AppPreferences.inMemory(), new ComponentLibrary(), List.of());
        EditorView themed = new EditorView(openDocument, services, window);
        assertThat(appearance.listenerCount()).isGreaterThan(0);

        appearance.setScheme(AppearanceTestSupport.withBackground(ColorScheme.LIGHT, Color.MAGENTA));
        themed.canvas().setSize(40, 40);
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        themed.canvas().paint(graphics);
        graphics.dispose();
        assertThat(image.getRGB(3, 3)).isEqualTo(Color.MAGENTA.getRGB());

        themed.dispose();
        assertThat(appearance.listenerCount()).isZero();
    }

    @Test
    void theViewFollowsTheTextFontAndForgetsItWhenDisposed() {
        int before = cl.almejo.vsim.ui.paint.TextFonts.listenerCount();
        EditorView followed = new EditorView(openDocument, new EditorServices(PainterRegistry.standard(),
                new Appearance(ColorScheme.LIGHT), AppPreferences.inMemory(), new ComponentLibrary(), List.of()),
                window);
        assertThat(cl.almejo.vsim.ui.paint.TextFonts.listenerCount()).isEqualTo(before + 1);
        followed.dispose();
        assertThat(cl.almejo.vsim.ui.paint.TextFonts.listenerCount()).isEqualTo(before);
    }

    @Test
    void twoViewsSharingServicesFollowTheSchemeAndEachDisposeRemovesOnlyItsOwnListeners() {
        Appearance appearance = new Appearance(ColorScheme.LIGHT);
        AppPreferences preferences = AppPreferences.inMemory();
        ComponentLibrary library = new ComponentLibrary();
        EditorServices services = new EditorServices(PainterRegistry.standard(), appearance, preferences, library,
                List.of());
        try (OpenDocument otherDocument = OpenDocument.createEmpty(StandardComponentTypes.registry())) {
            EditorView first = new EditorView(openDocument, services, window);
            int perView = appearance.listenerCount();
            EditorView second = new EditorView(otherDocument, services, window);
            assertThat(appearance.listenerCount()).isEqualTo(2 * perView);

            appearance.setScheme(AppearanceTestSupport.withBackground(ColorScheme.LIGHT, Color.MAGENTA));
            assertThat(backgroundOf(first)).isEqualTo(Color.MAGENTA.getRGB());
            assertThat(backgroundOf(second)).isEqualTo(Color.MAGENTA.getRGB());

            first.dispose();
            assertThat(appearance.listenerCount()).isEqualTo(perView);
            appearance.setScheme(AppearanceTestSupport.withBackground(ColorScheme.LIGHT, Color.CYAN));
            assertThat(backgroundOf(second)).isEqualTo(Color.CYAN.getRGB());

            second.dispose();
            assertThat(appearance.listenerCount()).isZero();
            assertThat(library.listenerCount()).isZero();
            assertThat(preferences.listenerCount()).isZero();
        }
    }

    private static int backgroundOf(EditorView editor) {
        editor.canvas().setSize(40, 40);
        BufferedImage image = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        editor.canvas().paint(graphics);
        graphics.dispose();
        return image.getRGB(3, 3);
    }

    @Test
    void shortcutActionsAreRegisteredInOrderAndTheRemoverTakesThemBack() {
        Action first = new AbstractAction("uno") {
            @Override
            public void actionPerformed(ActionEvent event) {
            }
        };
        Action second = new AbstractAction("dos") {
            @Override
            public void actionPerformed(ActionEvent event) {
            }
        };
        Runnable removeFirst = view.registerShortcutAction("test.first", first);
        view.registerShortcutAction("test.second", second);
        assertThat(view.shortcutActions()).containsExactly(entry("test.first", first), entry("test.second", second));
        assertThatThrownBy(() -> view.registerShortcutAction("test.first", second))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> view.shortcutActions().clear()).isInstanceOf(UnsupportedOperationException.class);
        removeFirst.run();
        assertThat(view.shortcutActions()).containsOnlyKeys("test.second");
    }

    // --- entering a user component (spec §4.4) ---

    @Test
    void enterWithOneCustomInstanceSelected() {
        openDocument.execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter())));
        Component instance = place(openDocument, SubcircuitTypes.typeIdOf(ExampleDefinitions.INVERTER), 0, 0,
                Map.of());
        view.selection().select(instance.id());

        assertThat(view.canvas().pressKeyOnTool(KeyEvent.VK_ENTER, false)).isTrue();

        assertThat(windowCalls).containsExactly("enter inverter " + instance.id().value());
        assertThat(enteredDocuments).containsExactly(openDocument);
    }

    @Test
    void enteringFromInsideAComponentEntersTheNestedOneWithItsPathInTheCircuit() {
        openDocument.execute(new PutDefinitionsCommand(List.of(ExampleDefinitions.inverter(),
                ExampleDefinitions.doubleInverter())));
        Component outer = place(openDocument, SubcircuitTypes.typeIdOf(ExampleDefinitions.DOUBLE_INVERTER), 0, 0,
                Map.of());
        OpenDocument body = openDocument.openBody(ExampleDefinitions.DOUBLE_INVERTER, Optional.of(outer.id().value()));
        EditorView inside = new EditorView(body, PainterRegistry.standard(), ColorScheme.LIGHT, window);
        try {
            Component nested = body.document().component(new cl.almejo.vsim.core.document.ElementId("c3"))
                    .orElseThrow();
            inside.enterComponent(nested);
            body.setContextPath(Optional.empty());
            inside.enterComponent(nested);
        } finally {
            inside.dispose();
            body.close();
        }
        assertThat(windowCalls).containsExactly("enter inverter " + outer.id().value() + "/c3", "enter inverter -");
        assertThat(enteredDocuments).containsExactly(openDocument, openDocument);
    }

    @Test
    void aBuiltInPartIsNeverEntered() {
        Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of());
        view.enterComponent(gate);
        view.selection().select(gate.id());
        view.canvas().pressKeyOnTool(KeyEvent.VK_ENTER, false);
        assertThat(windowCalls).isEmpty();
    }
}
