package cl.almejo.vsim.ui.window;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.shortcuts.KeyNames;
import cl.almejo.vsim.ui.shortcuts.ShortcutsExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.Action;
import javax.swing.JMenu;
import javax.swing.JPanel;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.List;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static org.assertj.core.api.Assertions.assertThat;

/** Alt+3 … Alt+6 and Ver ▸ Propiedades … Mapa de memoria: each one is the section's toggle. */
class InspectorShortcutsTest {

    private static final List<String> IDS = List.of(InspectorPanel.PROPERTIES, InspectorPanel.PROBLEMS,
            InspectorPanel.NOTES, InspectorPanel.MEMORY_MAP);

    private final OpenDocument openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private EditorView view;

    @BeforeEach
    void create() {
        Messages.initialize(Messages.SPANISH);
        EditorServices services = new EditorServices(PainterRegistry.standard(),
                new Appearance(ColorScheme.LIGHT), AppPreferences.inMemory(),
                new cl.almejo.vsim.core.library.ComponentLibrary(), List.of());
        view = new EditorView(openDocument, services, NO_WINDOW);
        for (String id : IDS) {
            if (view.inspector().title(id).isEmpty()) {
                view.inspector().addTab(id, id, InspectorPanel.PROPERTIES_ICON, new JPanel());
                view.inspector().showShortcut(id, view.inspectorToggleAction(id));
            }
        }
        view.inspector().close();
    }

    @AfterEach
    void close() {
        view.dispose();
        openDocument.close();
    }

    private void fire(String id) {
        view.inspectorToggleAction(id).actionPerformed(new ActionEvent(view, ActionEvent.ACTION_PERFORMED, ""));
    }

    @Test
    void firingOnAClosedPanelOpensThatSection() {
        for (String id : IDS) {
            view.inspector().close();
            fire(id);
            assertThat(view.inspector().isOpen()).isTrue();
            assertThat(view.inspector().selectedTab()).contains(id);
        }
    }

    @Test
    void firingOnTheOpenSectionClosesThePanel() {
        fire(InspectorPanel.NOTES);
        fire(InspectorPanel.NOTES);

        assertThat(view.inspector().isOpen()).isFalse();
    }

    @Test
    void firingAnotherSectionSwitchesToIt() {
        fire(InspectorPanel.NOTES);
        fire(InspectorPanel.PROBLEMS);

        assertThat(view.inspector().isOpen()).isTrue();
        assertThat(view.inspector().selectedTab()).contains(InspectorPanel.PROBLEMS);
    }

    @Test
    void thePanelsSubmenuListsThemRightAfterThePaletteWithTheirNames() {
        JMenu panels = MenuSlots.find(view.menu(MenuId.VIEW), MenuSlot.PANELS).orElseThrow();

        assertThat(texts(panels)).containsExactly("Árbol del circuito", "Paleta", "Propiedades", "Problemas", "Notas",
                "Mapa de memoria");
    }

    @Test
    void theKeysAreAltThreeToAltSixAndTheStripTooltipNamesThem() {
        ShortcutsExtension shortcuts = new ShortcutsExtension();
        Runnable uninstall = shortcuts.install(view);
        try {
            int[] digits = {KeyEvent.VK_3, KeyEvent.VK_4, KeyEvent.VK_5, KeyEvent.VK_6};
            for (int index = 0; index < IDS.size(); index++) {
                Action action = view.inspectorToggleAction(IDS.get(index));
                assertThat(action.getValue(Action.ACCELERATOR_KEY)).isEqualTo(
                        javax.swing.KeyStroke.getKeyStroke(digits[index], InputEvent.ALT_DOWN_MASK));
            }
            assertThat(((InspectorStrip) view.inspector().strip()).tooltip(InspectorPanel.PROPERTIES))
                    .contains(KeyNames.describe(
                            javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_3, InputEvent.ALT_DOWN_MASK)));
        } finally {
            uninstall.run();
        }
    }

    @Test
    void verPanelesChecksTheSectionShownAgainWhenABorrowingSectionLeaves() {
        view.inspector().addTab("guide", "Guía", InspectorPanel.NOTES_ICON, new JPanel(),
                new InspectorPanel.Closing("Cerrar la guía", () -> { }, InspectorState.initial()));
        view.inspector().showTab("guide");
        assertThat(view.inspectorToggleAction(InspectorPanel.PROPERTIES).getValue(Action.SELECTED_KEY))
                .isEqualTo(false);

        view.inspector().removeTab("guide"); // it moves to another tab: this panel shows its first section again

        assertThat(view.inspector().selectedTab()).contains(InspectorPanel.PROPERTIES);
        assertThat(view.inspectorToggleAction(InspectorPanel.PROPERTIES).getValue(Action.SELECTED_KEY))
                .isEqualTo(true);
    }
}
