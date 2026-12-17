package cl.almejo.vsim.ui.shortcuts;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.icons.ActionIcons;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.preferences.PreferencesFeature;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.awaitSimulation;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

class ShortcutsExtensionTest {

    private static final int CONTROL = InputEvent.CTRL_DOWN_MASK;
    private final List<EditorView> views = new ArrayList<>();
    private OpenDocument openDocument;
    private EditorServices services;
    private AppPreferences preferences;
    private KeyBindings bindings;
    private EditorView view;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        services = EditorServices.of(PainterRegistry.standard(), ColorScheme.LIGHT)
                .withExtensions(List.of(new PreferencesFeature(), new ShortcutsExtension()));
        preferences = services.preferences();
        bindings = new KeyBindings(preferences);
        view = newView();
    }

    @AfterEach
    void close() {
        views.forEach(EditorView::dispose);
        openDocument.close();
    }

    private EditorView newView() {
        EditorView created = new EditorView(openDocument, services, NO_WINDOW);
        views.add(created);
        return created;
    }

    private static KeyStroke control(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, CONTROL);
    }

    private static KeyStroke plain(int keyCode) {
        return KeyStroke.getKeyStroke(keyCode, 0);
    }

    private InputMap canvasKeys(EditorView target) {
        return target.canvas().getInputMap(JComponent.WHEN_FOCUSED);
    }

    private static JMenuItem itemOf(JMenu menu, Action action) {
        for (int index = 0; index < menu.getItemCount(); index++) {
            JMenuItem item = menu.getItem(index);
            if (item != null && item.getAction() == action) {
                return item;
            }
            if (item instanceof JMenu submenu) {
                try {
                    return itemOf(submenu, action);
                } catch (AssertionError notInThisSubmenu) {
                    continue; // look in the next item
                }
            }
        }
        throw new AssertionError("no menu item for " + action.getValue(Action.NAME));
    }

    @Test
    void everyTrackCActionHasItsActionInAHeadlessView() {
        Map<String, Action> actions = ShortcutsExtension.actionsOf(view);
        assertThat(actions.keySet()).containsAll(ShortcutCatalogTest.TRACK_C_IDS);
        assertThat(actions.get("file.save")).isSameAs(view.actions().save());
        assertThat(actions.get("edit.cut")).isSameAs(view.selectionActions().cut());
        assertThat(actions.get("edit.label")).isSameAs(view.labelFeatures().actions().editLabel());
        assertThat(actions.get("view.nextProblem")).isSameAs(view.problems().nextProblem());
        assertThat(actions.get("window.newView")).isSameAs(view.actions().newView());
        assertThat(actions.get("file.preferences")).isSameAs(view.shortcutActions().get("file.preferences"));
    }

    @Test
    void defaultsKeepTodaysAcceleratorsAndCanvasKeysUnderTheExtensionsNames() {
        assertThat(view.actions().save().getValue(Action.ACCELERATOR_KEY)).isEqualTo(control(KeyEvent.VK_S));
        assertThat(view.actions().start().getValue(Action.ACCELERATOR_KEY)).isNull();
        assertThat(view.actions().delete().getValue(Action.ACCELERATOR_KEY)).isNull();
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_DELETE))).isEqualTo("shortcut.edit.delete");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_F2))).isEqualTo("shortcut.edit.label");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_F8))).isEqualTo("shortcut.view.nextProblem");
        assertThat(view.canvas().getActionMap().get("shortcut.edit.rotateClockwise"))
                .isSameAs(view.actions().rotateClockwise());
    }

    @Test
    void appliesAChangedAcceleratorToTheMenuActionAtOnce() {
        bindings.assign("file.save", control(KeyEvent.VK_G));
        assertThat(view.actions().save().getValue(Action.ACCELERATOR_KEY)).isEqualTo(control(KeyEvent.VK_G));
        assertThat(itemOf(view.menu(MenuId.FILE), view.actions().save()).getAccelerator())
                .isEqualTo(control(KeyEvent.VK_G));
        assertThat(view.actions().undo().getValue(Action.ACCELERATOR_KEY)).isEqualTo(control(KeyEvent.VK_Z));
        bindings.assign("simulation.start", plain(KeyEvent.VK_F5));
        assertThat(view.actions().start().getValue(Action.ACCELERATOR_KEY)).isEqualTo(plain(KeyEvent.VK_F5));
    }

    @Test
    void reassigningLeavesTheOtherActionWithoutAShortcut() {
        bindings.assign("edit.selectAll", control(KeyEvent.VK_S));
        assertThat(view.selectionActions().selectAll().getValue(Action.ACCELERATOR_KEY))
                .isEqualTo(control(KeyEvent.VK_S));
        assertThat(view.actions().save().getValue(Action.ACCELERATOR_KEY)).isNull();
    }

    @Test
    void movesACanvasBindingWithoutLeavingTheOldStrokeBound() {
        bindings.assign("edit.rotateClockwise", plain(KeyEvent.VK_T));
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_T))).isEqualTo("shortcut.edit.rotateClockwise");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_R))).isNull();
        bindings.assign("edit.rotateClockwise", control(KeyEvent.VK_T));
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_T))).isNull();
        bindings.assign("view.selectTool", control(KeyEvent.VK_T)); // a window action takes Ctrl+T from the canvas
        assertThat(canvasKeys(view).get(control(KeyEvent.VK_T))).isNull();
        assertThat(view.actions().selectTool().getValue(Action.ACCELERATOR_KEY)).isEqualTo(control(KeyEvent.VK_T));
        bindings.reset("edit.rotateClockwise");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_R))).isEqualTo("shortcut.edit.rotateClockwise");
    }

    @Test
    void deleteKeepsItsFixedBackspaceAliasWhenItsShortcutMoves() {
        bindings.assign("edit.delete", control(KeyEvent.VK_DELETE));
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_DELETE))).isNull();
        assertThat(canvasKeys(view).get(control(KeyEvent.VK_DELETE))).isEqualTo("shortcut.edit.delete");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_BACK_SPACE))).isEqualTo("delete");
        assertThat(view.canvas().getActionMap().get("delete")).isSameAs(view.actions().delete());
        bindings.clear("edit.delete");
        assertThat(canvasKeys(view).get(control(KeyEvent.VK_DELETE))).isNull();
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_BACK_SPACE))).isEqualTo("delete");
    }

    @Test
    void storedOverridesApplyWhenTheViewOpensAndInEveryView() {
        preferences.shortcutsNode().put("file.open", "ctrl pressed J");
        EditorView later = newView();
        assertThat(later.actions().open().getValue(Action.ACCELERATOR_KEY)).isEqualTo(control(KeyEvent.VK_J));
        bindings.assign("view.nextProblem", plain(KeyEvent.VK_F12));
        for (EditorView each : List.of(view, later)) {
            assertThat(canvasKeys(each).get(plain(KeyEvent.VK_F12))).isEqualTo("shortcut.view.nextProblem");
            assertThat(canvasKeys(each).get(plain(KeyEvent.VK_F8))).isNull();
        }
    }

    @Test
    void disposingRemovesThePreferencesListener() {
        int withOneView = preferences.listenerCount();
        EditorView second = newView();
        // the shortcuts follow it, and so do the pane (it repaints when «Animaciones» changes and re-tells the
        // gesture phrase when the invert key changes), the wires' Editar ▸ «Dibujar cables» and the circuit's
        // Propiedades ▸ «Historia para volver atrás» (it shows the preferences' values while it follows them)
        assertThat(preferences.listenerCount()).isEqualTo(withOneView + 5);
        views.remove(second);
        second.dispose();
        assertThat(preferences.listenerCount()).isEqualTo(withOneView);
    }

    @Test
    void releasingRemovesOnlyTheStrokeTheEditorBoundAndKeepsItsAliases() {
        // the default strokes now answer to the extension's names, not the editor's own
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_R))).isEqualTo("shortcut.edit.rotateClockwise");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_BACK_SPACE))).isEqualTo("delete");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_DELETE))).isEqualTo("shortcut.edit.delete");
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_F8))).isEqualTo("shortcut.view.nextProblem");
        assertThat(canvasKeys(view).get(KeyStroke.getKeyStroke(KeyEvent.VK_F8, InputEvent.SHIFT_DOWN_MASK)))
                .isEqualTo("shortcut.view.previousProblem");
    }

    @Test
    void twoActionsSharingAStoredStrokeLeaveItToTheFirstInCatalogOrder() {
        preferences.shortcutsNode().put("edit.rotateCounterClockwise", "pressed R"); // rotateClockwise's default
        preferences.shortcutsNode().put("edit.cut", "ctrl pressed S"); // file.save's default
        preferences.shortcutsChanged();
        assertThat(canvasKeys(view).get(plain(KeyEvent.VK_R))).isEqualTo("shortcut.edit.rotateClockwise");
        assertThat(canvasKeys(view).get(KeyStroke.getKeyStroke(KeyEvent.VK_R, InputEvent.SHIFT_DOWN_MASK))).isNull();
        assertThat(view.actions().save().getValue(Action.ACCELERATOR_KEY)).isEqualTo(control(KeyEvent.VK_S));
        assertThat(view.selectionActions().cut().getValue(Action.ACCELERATOR_KEY)).isNull();
    }

    /** The item of {@code action} anywhere in {@code menu}, inside its submenus too. */
    private static JMenuItem deepItemOf(JMenu menu, Action action) {
        for (java.awt.Component child : menu.getMenuComponents()) {
            if (child instanceof JMenu submenu) {
                JMenuItem found = findIn(submenu, action);
                if (found != null) {
                    return found;
                }
            } else if (child instanceof JMenuItem item && item.getAction() == action) {
                return item;
            }
        }
        throw new AssertionError("no menu item for " + action.getValue(Action.NAME));
    }

    private static JMenuItem findIn(JMenu menu, Action action) {
        try {
            return deepItemOf(menu, action);
        } catch (AssertionError notThere) {
            return null;
        }
    }

    @Test
    void theMenuItemsOfCanvasKeysShowTheirKeyAndFollowAReassignment() {
        JMenuItem delete = itemOf(view.menu(MenuId.EDIT), view.actions().delete());
        assertThat(delete.getAccelerator()).isEqualTo(plain(KeyEvent.VK_DELETE));
        assertThat(itemOf(view.menu(MenuId.EDIT), view.actions().rotateClockwise()).getAccelerator())
                .isEqualTo(plain(KeyEvent.VK_R));
        assertThat(itemOf(view.menu(MenuId.EDIT), view.labelFeatures().actions().editLabel()).getAccelerator())
                .isEqualTo(plain(KeyEvent.VK_F2));
        assertThat(itemOf(view.menu(MenuId.EDIT), view.problems().nextProblem()).getAccelerator())
                .isEqualTo(plain(KeyEvent.VK_F8));
        assertThat(deepItemOf(view.menu(MenuId.VIEW), view.actions().zoomToFit()).getAccelerator())
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_1, InputEvent.SHIFT_DOWN_MASK));
        assertThat(deepItemOf(view.menu(MenuId.VIEW), view.actions().zoomToSelection()).getAccelerator())
                .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_2, InputEvent.SHIFT_DOWN_MASK));
        assertThat(itemOf(view.menu(MenuId.TOOLS), view.actions().zoomTool()).getAccelerator())
                .isEqualTo(plain(KeyEvent.VK_Z));

        bindings.assign("edit.delete", control(KeyEvent.VK_DELETE)); // Retroceso is Borrar's fixed alias, not free

        assertThat(delete.getAccelerator()).isEqualTo(control(KeyEvent.VK_DELETE));
        assertThat(view.actions().delete().getValue(Action.ACCELERATOR_KEY))
                .as("still a canvas key: no menu accelerator that would fire while typing").isNull();
        assertThat((String) view.actions().delete().getValue(Action.SHORT_DESCRIPTION))
                .contains("(" + KeyNames.describe(control(KeyEvent.VK_DELETE)) + ")");
    }

    @Test
    void pressingACanvasKeyWithItsMenuItemShownRunsTheActionOnce() {
        cl.almejo.vsim.core.document.Component gate = place(openDocument, StandardComponentTypes.BUFFER, 0, 0,
                Map.of(StandardComponentTypes.NEGATE, true));
        view.selection().select(gate.id());
        int[] deletions = {0};
        view.actions().addDeleteListener(ids -> deletions[0]++);
        KeyStroke delete = plain(KeyEvent.VK_DELETE);
        JMenuItem item = itemOf(view.menu(MenuId.EDIT), view.actions().delete());

        boolean menuRan = ((cl.almejo.vsim.ui.actions.ShownAcceleratorItem) item).processKeyBinding(delete,
                new KeyEvent(item, KeyEvent.KEY_PRESSED, 0L, 0, KeyEvent.VK_DELETE, KeyEvent.CHAR_UNDEFINED),
                JComponent.WHEN_IN_FOCUSED_WINDOW, true);
        Object name = canvasKeys(view).get(delete);
        view.canvas().getActionMap().get(name).actionPerformed(
                new java.awt.event.ActionEvent(view.canvas(), java.awt.event.ActionEvent.ACTION_PERFORMED, ""));

        assertThat(menuRan).isFalse();
        assertThat(deletions[0]).isEqualTo(1);
        assertThat(openDocument.document().component(gate.id())).isEmpty();
    }

    @Test
    void aDisabledDeleteSaysWhyInItsTooltip() {
        view.selection().clear();

        String tooltip = (String) view.actions().delete().getValue(Action.SHORT_DESCRIPTION);

        assertThat(view.actions().delete().isEnabled()).isFalse();
        assertThat(tooltip).contains(KeyNames.describe(plain(KeyEvent.VK_DELETE)))
                .contains(cl.almejo.vsim.ui.i18n.Messages.text("reason.needsSelection"));
    }

    private static AbstractButton toolbarButton(EditorView target, Action action) {
        return Arrays.stream(target.toolBar().getComponents())
                .filter(AbstractButton.class::isInstance)
                .map(AbstractButton.class::cast)
                .filter(button -> button.getAction() == action)
                .findFirst().orElseThrow();
    }

    private static String withShortcut(String text, KeyStroke stroke) {
        return text + " (" + KeyNames.describe(stroke) + ")";
    }

    private EditorView iconView() {
        EditorView created = new EditorView(openDocument,
                services.withExtensions(List.of(new ActionIcons(), new PreferencesFeature(), new ShortcutsExtension())),
                NO_WINDOW);
        views.add(created);
        return created;
    }

    @Test
    void toolbarTooltipsEndWithTheCurrentShortcutAndFollowRebindings() {
        EditorView icons = iconView();
        AbstractButton save = toolbarButton(icons, icons.actions().save());
        AbstractButton center = toolbarButton(icons, icons.actions().start());
        assertThat(save.getToolTipText()).isEqualTo(withShortcut("Guardar", control(KeyEvent.VK_S)));
        assertThat(center.getToolTipText()).as("no shortcut, no parentheses").isEqualTo("Iniciar");

        bindings.assign("simulation.start", control(KeyEvent.VK_J));
        assertThat(center.getToolTipText()).isEqualTo(withShortcut("Iniciar", control(KeyEvent.VK_J)));
        bindings.clear("file.save");
        assertThat(save.getToolTipText()).isEqualTo("Guardar");
        bindings.reset("file.save");
        assertThat(save.getToolTipText()).isEqualTo(withShortcut("Guardar", control(KeyEvent.VK_S)));
    }

    @Test
    void theStepButtonsKeepTheirKeyInTheTooltipRunningAndPausedWithTheReasonAfterIt() {
        EditorView stepping = new EditorView(openDocument, services.withExtensions(List.of(
                new cl.almejo.vsim.ui.stepping.StepExtension(), new ActionIcons(), new PreferencesFeature(),
                new ShortcutsExtension())), NO_WINDOW);
        views.add(stepping);
        place(openDocument, StandardComponentTypes.CLOCK, 0, 0, Map.of());
        AbstractButton advance = toolbarButton(stepping, stepping.shortcutActions().get("simulation.advance"));
        String withKey = withShortcut("Avanzar al próximo evento", plain(KeyEvent.VK_F7));
        awaitSimulation(openDocument);
        stepping.canvas().refreshSnapshot();

        assertThat(advance.getToolTipText()).as("running").isEqualTo(withKey + " — Pausa la simulación primero");

        openDocument.pause();
        awaitSimulation(openDocument);
        stepping.canvas().refreshSnapshot();
        assertThat(advance.getToolTipText()).as("paused").isEqualTo(withKey);
    }

    @Test
    void theUndoTooltipFollowsItsNameAndADescriptionWinsOverTheName() {
        EditorView icons = iconView();
        AbstractButton undo = toolbarButton(icons, icons.actions().undo());
        assertThat(undo.getToolTipText()).isEqualTo(withShortcut("Deshacer", control(KeyEvent.VK_Z)));
        place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        String name = (String) icons.actions().undo().getValue(Action.NAME);
        assertThat(name).startsWith("Deshacer ").isNotEqualTo("Deshacer");
        assertThat(undo.getToolTipText()).isEqualTo(withShortcut(name, control(KeyEvent.VK_Z)));

        icons.actions().start().putValue(Action.SHORT_DESCRIPTION, "Lleva el circuito al centro");
        bindings.assign("simulation.start", control(KeyEvent.VK_J));
        assertThat(toolbarButton(icons, icons.actions().start()).getToolTipText())
                .isEqualTo(withShortcut("Lleva el circuito al centro", control(KeyEvent.VK_J)));
    }

    @Test
    void disposingStopsFollowingTheToolbar() {
        EditorView plain = new EditorView(openDocument,
                EditorServices.of(PainterRegistry.standard(), ColorScheme.LIGHT), NO_WINDOW);
        views.add(plain);
        Runnable removal = new ShortcutsExtension().install(plain);
        AbstractButton center = toolbarButton(plain, plain.actions().start());
        removal.run();
        plain.actions().start().putValue(Action.SHORT_DESCRIPTION, "otra cosa");
        assertThat(center.getToolTipText()).as("Swing shows the new description, nothing adds a shortcut")
                .isEqualTo("otra cosa");
        AbstractButton undo = toolbarButton(plain, plain.actions().undo());
        String before = undo.getToolTipText();
        place(openDocument, StandardComponentTypes.BUFFER, 0, 0, Map.of(StandardComponentTypes.NEGATE, true));
        assertThat(undo.getToolTipText()).isEqualTo(before);
    }
}
