package cl.almejo.vsim.ui.preferences;

import cl.almejo.vsim.ui.ai.AiPreferencesPanel;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.ShortcutsPanel;
import cl.almejo.vsim.ui.verilog.VerilogPreferencesPanel;
import org.junit.jupiter.api.Test;

import javax.swing.JOptionPane;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PreferencesDialogTest {

    private static PreferencesPanel panel(AppPreferences preferences) {
        return PreferencesDialog.panel(preferences, (parent, current) -> Optional.empty(), Optional.empty(),
                Optional.empty());
    }

    @Test
    void theGroupsAreEightInOrderWithALineBeforeTheShortcuts() {
        PreferencesPanel panel = panel(AppPreferences.inMemory());

        assertThat(PreferencesDialog.GROUP_IDS).containsExactly("general", "appearance", "accessibility", "files",
                "simulation", "verilog", "shortcuts", "ai");
        assertThat(panel.visibleGroupIds()).isEqualTo(PreferencesDialog.GROUP_IDS);
        assertThat(panel.groups()).extracting(PreferencesGroup::separatorBefore)
                .containsExactly(false, false, false, false, false, false, true, false);
        assertThat(panel.groups()).extracting(group -> Messages.text(group.titleKey())).containsExactly("General",
                "Aspecto", "Accesibilidad", "Archivos", "Simulación", "Verilog", "Atajos de teclado", "IA");
        assertThat(panel.groups().get(5).page()).isInstanceOf(VerilogPreferencesPanel.class);
        assertThat(panel.groups().get(6).page()).isInstanceOf(ShortcutsPanel.class);
        assertThat(panel.groups().get(7).page()).isInstanceOf(AiPreferencesPanel.class);
        panel.dispose();
    }

    @Test
    void closingTheDialogStopsEveryPageFollowingThePreferences() {
        AppPreferences preferences = AppPreferences.inMemory();
        int listeners = preferences.listenerCount();
        PreferencesPanel panel = panel(preferences);
        assertThat(preferences.listenerCount()).isGreaterThan(listeners);

        panel.dispose();

        assertThat(preferences.listenerCount()).isEqualTo(listeners);
    }

    @Test
    void theDialogOpensWithTheSearchFieldFocusedNotTheCloseButton() {
        PreferencesPanel panel = panel(AppPreferences.inMemory());
        panel.searchField().setText("tema");
        panel.searchField().select(0, 0);

        JOptionPane pane = PreferencesDialog.optionPane(panel);
        PreferencesDialog.focusSearchWhenOpened(panel).windowOpened(null);

        assertThat(pane.getInitialValue()).as("no initial button that takes the focus").isNull();
        assertThat(pane.getOptions()).hasSize(1);
        assertThat(panel.searchField().getSelectedText()).isEqualTo("tema");
        panel.dispose();
    }

    @Test
    void theContentScrollsWhenTheDialogIsCutToASmallScreen() {
        PreferencesPanel panel = panel(AppPreferences.inMemory());
        JOptionPane pane = PreferencesDialog.optionPane(panel);

        assertThat(pane.getMessage()).isInstanceOf(javax.swing.JScrollPane.class);
        javax.swing.JScrollPane scroll = (javax.swing.JScrollPane) pane.getMessage();
        assertThat(javax.swing.SwingUtilities.isDescendingFrom(panel, scroll.getViewport())).isTrue();
        scroll.setSize(900,
                150); // less than the widest page, and far less tall than any, as at 200 % on a 1366 x 768 screen
        scroll.doLayout();
        assertThat(scroll.getVerticalScrollBar().isVisible()).isTrue();
        scroll.getViewport().doLayout();
        scroll.getViewport().getView().doLayout();
        assertThat(scroll.getHorizontalScrollBar().isVisible()).as("only vertical scrolling").isFalse();
        assertThat(panel.getWidth()).as("the page follows the viewport").isEqualTo(scroll.getViewport().getWidth());
        panel.dispose();
    }

    @Test
    void theShortcutsCountFollowsTheFieldOfItsOwnPanelAndTheDialogsSearchDrivesItAgain() {
        PreferencesPanel panel = panel(AppPreferences.inMemory());
        ShortcutsPanel shortcuts = (ShortcutsPanel) panel.groups().get(6).page();
        panel.searchField().setText("copiar");
        int fromDialog = panel.countFor("shortcuts");
        assertThat(fromDialog).isPositive().isEqualTo(shortcuts.matchCount("copiar"));

        shortcuts.setQuery("zzzzzz"); // the user types in the panel's own field

        assertThat(panel.countFor("shortcuts")).isZero();
        assertThat(panel.visibleGroupIds()).as("the page the user is typing in stays").contains("shortcuts");
        assertThat(panel.searchField().getText()).as("no loop back into the dialog's search").isEqualTo("copiar");

        panel.searchField().setText("pegar");

        assertThat(shortcuts.query()).isEqualTo("pegar");
        assertThat(panel.countFor("shortcuts")).isPositive().isEqualTo(shortcuts.matchCount("pegar"));
        panel.dispose();
    }
}
