package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;
import cl.almejo.vsim.ui.window.MenuSlot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JMenuItem;
import java.util.List;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.itemsDeep;
import static org.assertj.core.api.Assertions.assertThat;

/** One item of the Lógica menu for a machine feature: the item, its search words and its shortcut id, all undone. */
class MachineLogicItemTest {

    private OpenDocument document;
    private EditorView view;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        document = OpenDocument.createEmpty(StandardComponentTypes.registry());
        view = new EditorView(document, new EditorServices(PainterRegistry.standard(),
                new Appearance(ColorScheme.LIGHT), AppPreferences.inMemory(), new ComponentLibrary(), List.of()),
                NO_WINDOW);
    }

    @AfterEach
    void close() {
        view.dispose();
        document.close();
    }

    private Optional<JMenuItem> item(Action action) {
        return itemsDeep(view.menu(MenuId.LOGIC)).stream().filter(item -> item.getAction() == action).findFirst();
    }

    @Test
    void theItemGoesInItsSlotWithItsSearchWordsAndShortcutAndTheTeardownTakesThemAway() {
        Action action = Actions.of(Messages.text("action.inferMachine"), () -> { });
        Teardown teardown = new Teardown();

        MachineLogicItem.put(view, teardown, action, MachineInferenceEntry.SHORTCUT_ID, MenuSlot.INFER_MACHINE,
                "action.inferMachine.searchTerms");

        assertThat(item(action)).hasValueSatisfying(item -> assertThat(item.getClientProperty(Actions.SEARCH_TERMS))
                .isEqualTo(Messages.text("action.inferMachine.searchTerms")));
        assertThat(view.shortcutActions().get(MachineInferenceEntry.SHORTCUT_ID)).isSameAs(action);

        teardown.run();

        assertThat(item(action)).isEmpty();
        assertThat(view.shortcutActions().get(MachineInferenceEntry.SHORTCUT_ID)).isNotSameAs(action);
    }
}
