package cl.almejo.vsim.ui.window;

import cl.almejo.vsim.ui.EditorFixture;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The Ver check item that mirrors a boolean preference, tried on the «Minimapa» switch. */
class PreferenceCheckItemTest {

    private static final String SHORTCUT = "view.minimap";
    private static final PreferenceCheckItem MINIMAP = new PreferenceCheckItem("action.minimap", "minimap.searchTerms",
            MenuSlot.MINIMAP, SHORTCUT, AppPreferences::showMinimap, AppPreferences::setShowMinimap);

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final EditorFixture fixture = EditorFixture.create(preferences);
    private final EditorView view = fixture.view();

    @AfterEach
    void close() {
        fixture.close();
    }

    private List<JCheckBoxMenuItem> items() {
        Optional<JMenu> show = MenuSlots.find(view.menu(MenuId.VIEW), MenuSlot.SHOW);
        List<JCheckBoxMenuItem> found = new ArrayList<>();
        for (Component child : show.map(JMenu::getMenuComponents).orElse(new Component[0])) {
            if (child instanceof JCheckBoxMenuItem item) {
                found.add(item);
            }
        }
        return found;
    }

    @Test
    void theItemShowsThePreferenceNamesItsSearchTermsAndRegistersItsShortcut() {
        MINIMAP.install(view);

        JCheckBoxMenuItem item = items().getFirst();
        assertThat(item.getText()).isEqualTo("Minimapa");
        assertThat(item.isSelected()).isEqualTo(preferences.showMinimap());
        assertThat(item.getClientProperty(Actions.SEARCH_TERMS)).asString().contains("minimapa");
        assertThat(view.shortcutActions()).containsKey(SHORTCUT);
    }

    @Test
    void clickingFlipsThePreferenceAndAChangeFromElsewhereMovesTheCheck() {
        MINIMAP.install(view);
        JCheckBoxMenuItem item = items().getFirst();
        boolean before = preferences.showMinimap();

        item.doClick();
        assertThat(preferences.showMinimap()).isEqualTo(!before);

        preferences.setShowMinimap(before);
        assertThat(item.isSelected()).isEqualTo(before);
    }

    @Test
    void takingItBackRemovesTheItemTheShortcutAndTheListener() {
        Runnable uninstall = MINIMAP.install(view);
        JCheckBoxMenuItem item = items().getFirst();

        uninstall.run();
        preferences.setShowMinimap(!preferences.showMinimap());

        assertThat(items()).isEmpty();
        assertThat(view.shortcutActions()).doesNotContainKey(SHORTCUT);
        assertThat(item.isSelected()).isNotEqualTo(preferences.showMinimap());
    }
}
