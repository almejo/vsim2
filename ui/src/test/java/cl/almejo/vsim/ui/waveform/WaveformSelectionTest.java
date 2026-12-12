package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Probe;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.Keys;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static cl.almejo.vsim.ui.UiTestSupport.texts;
import static org.assertj.core.api.Assertions.assertThat;

/** Several rows selected in the waveform panel (card quitar-varias-senales): clicks, keys, counter and menu. */
class WaveformSelectionTest {

    private OpenDocument openDocument;
    private ProbeActions actions;
    private WaveformPanel panel;
    private List<String> ids;

    @BeforeEach
    void create() {
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        actions = new ProbeActions(openDocument);
        panel = new WaveformPanel(openDocument, actions, () -> ColorScheme.LIGHT,
                (parent, title, message, initialText) -> Optional.empty(), probeId -> { }, () -> { });
        // Switch c1 → NOT c2 → NOT c3 → LED c4: channels c1.out, c2.out, c3.out
        ids = actions.addSelection(List.of(
                place(openDocument, StandardComponentTypes.SWITCH, 0, 0, Map.of()).id(),
                place(openDocument, StandardComponentTypes.BUFFER, 4, -1, Map.of(StandardComponentTypes.NEGATE, true)).id(),
                place(openDocument, StandardComponentTypes.BUFFER, 8, -1, Map.of(StandardComponentTypes.NEGATE, true)).id(),
                place(openDocument, StandardComponentTypes.LED, 11, -2, Map.of()).id())).addedIds();
        panel.probesChanged();
    }

    @AfterEach
    void close() {
        panel.dispose();
        openDocument.close();
    }

    private void pressPanelKey(int keyCode, int modifiers) {
        KeyStroke stroke = KeyStroke.getKeyStroke(keyCode, modifiers);
        Object name = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(stroke);
        assertThat(name).as("bound: " + stroke).isNotNull();
        perform(panel.getActionMap().get(name));
    }

    private void pressRow(JComponent component, int row, int modifiers, int button) {
        int y = row * WaveformPainter.rowHeight() + 2;
        int buttonMask = button == MouseEvent.BUTTON1 ? InputEvent.BUTTON1_DOWN_MASK : InputEvent.BUTTON3_DOWN_MASK;
        component.dispatchEvent(new MouseEvent(component, MouseEvent.MOUSE_PRESSED, 0, modifiers | buttonMask, 10, y,
                1, false, button));
    }

    private static JMenuItem item(JPopupMenu menu, String text) {
        for (java.awt.Component child : menu.getComponents()) {
            if (child instanceof JMenuItem item && item.getText().equals(text)) {
                return item;
            }
        }
        throw new AssertionError("no item " + text + " in " + texts(menu));
    }

    @Test
    void controlClickOnTheNamesSelectsSeveralRowsAndDeleteRemovesThemInOneUndoStep() {
        List<Probe> before = openDocument.document().probes();
        pressRow(panel.names(), 0, 0, MouseEvent.BUTTON1);
        pressRow(panel.names(), 2, InputEvent.CTRL_DOWN_MASK, MouseEvent.BUTTON1);

        assertThat(panel.selectedIds()).containsExactly(ids.get(0), ids.get(2));
        assertThat(panel.selectedCountText()).contains("2 canales elegidos");

        pressPanelKey(KeyEvent.VK_DELETE, 0);

        assertThat(panel.channelNames()).containsExactly("c2.out");
        assertThat(panel.selectedIds()).as("nothing stays selected").isEmpty();
        assertThat(panel.selectedCountText()).isEmpty();
        openDocument.history().undo();
        assertThat(openDocument.document().probes()).containsExactlyElementsOf(before);
    }

    @Test
    void shiftClickSelectsARangeAndBackspaceRemovesItToo() {
        panel.clickRow(ids.get(0), RowClick.SINGLE);
        panel.clickRow(ids.get(1), RowClick.RANGE);
        assertThat(panel.selectedIds()).containsExactly(ids.get(0), ids.get(1));

        pressPanelKey(KeyEvent.VK_BACK_SPACE, 0);

        assertThat(panel.channelNames()).containsExactly("c3.out");
    }

    @Test
    void controlClickOnThePlotSelectsLikeOnTheNames() {
        pressRow(panel.plot(), 1, 0, MouseEvent.BUTTON1);
        pressRow(panel.plot(), 2, InputEvent.CTRL_DOWN_MASK, MouseEvent.BUTTON1);
        assertThat(panel.selectedIds()).containsExactly(ids.get(1), ids.get(2));

        pressRow(panel.plot(), 0, InputEvent.SHIFT_DOWN_MASK, MouseEvent.BUTTON1);
        assertThat(panel.selectedIds()).as("the range from the last clicked row").containsExactlyElementsOf(ids);
    }

    @Test
    void controlASelectsEveryRowAndEscapeSelectsNone() {
        pressPanelKey(KeyEvent.VK_A, InputEvent.CTRL_DOWN_MASK);
        assertThat(panel.selectedIds()).containsExactlyElementsOf(ids);
        assertThat(panel.selectedCountText()).contains("3 canales elegidos");

        pressPanelKey(KeyEvent.VK_ESCAPE, 0);
        assertThat(panel.selectedIds()).isEmpty();

        pressPanelKey(KeyEvent.VK_DELETE, 0);
        assertThat(panel.channelNames()).as("Supr with nothing selected does nothing").hasSize(3);
    }

    private boolean escapeReachesTheParent() {
        javax.swing.JPanel parent = new javax.swing.JPanel();
        int[] reached = {0};
        Keys.bind(parent, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                "parentEscape", () -> reached[0]++);
        parent.add(panel);
        KeyEvent escape = new KeyEvent(panel.names(), KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ESCAPE,
                KeyEvent.CHAR_UNDEFINED);
        javax.swing.SwingUtilities.processKeyBindings(escape);
        parent.remove(panel);
        return reached[0] == 1;
    }

    @Test
    void escapeWithNothingSelectedGoesOnToTheAncestorsAndWithASelectionClearsIt() {
        assertThat(escapeReachesTheParent()).as("nothing selected: the editor's Esc gets it").isTrue();

        panel.clickRow(ids.get(0), RowClick.SINGLE);
        assertThat(escapeReachesTheParent()).as("a selection: the panel consumes Esc").isFalse();
        assertThat(panel.selectedIds()).isEmpty();
    }

    @Test
    void theMenuOfASelectedRowActsOnTheWholeSelection() {
        panel.clickRow(ids.get(0), RowClick.SINGLE);
        panel.clickRow(ids.get(1), RowClick.TOGGLE);
        pressRow(panel.names(), 1, 0, MouseEvent.BUTTON3);
        assertThat(panel.selectedIds()).as("a right press on a selected row keeps the selection")
                .containsExactly(ids.get(0), ids.get(1));

        JPopupMenu menu = panel.menuOfRow(ids.get(1)).orElseThrow();
        assertThat(texts(menu)).containsExactly("Renombrar…", "---", "Subir", "Bajar", "---",
                "Quitar 2 canales", "Quitar todos", "---", "Mostrar en el circuito");
        for (String single : List.of("Renombrar…", "Subir", "Bajar", "Mostrar en el circuito")) {
            JMenuItem singleItem = item(menu, single);
            assertThat(singleItem.isEnabled()).as(single).isFalse();
            assertThat(Actions.disabledReason(singleItem.getAction())).as(single)
                    .contains("Solo para un canal: elige uno");
        }

        item(menu, "Quitar 2 canales").doClick(0);
        assertThat(panel.channelNames()).containsExactly("c3.out");
        assertThat(openDocument.history().undoDescription()).contains("command.removeProbes|2");
    }

    @Test
    void aRightPressOnARowOutsideTheSelectionSelectsItAlone() {
        panel.clickRow(ids.get(0), RowClick.SINGLE);
        panel.clickRow(ids.get(1), RowClick.TOGGLE);
        pressRow(panel.names(), 2, 0, MouseEvent.BUTTON3);

        assertThat(panel.selectedIds()).containsExactly(ids.get(2));
        assertThat(texts(panel.menuOfRow(ids.get(2)).orElseThrow())).contains("Quitar");
    }

    @Test
    void channelsRemovedElsewhereLeaveTheSelection() {
        pressPanelKey(KeyEvent.VK_A, InputEvent.CTRL_DOWN_MASK);
        actions.remove(ids.get(1)); // as a delete on the canvas would
        panel.probesChanged();

        assertThat(panel.selectedIds()).containsExactly(ids.get(0), ids.get(2));
        assertThat(panel.selectedCountText()).contains("2 canales elegidos");
    }

    @Test
    void theArrowsFollowTheLastClickedRow() {
        panel.clickRow(ids.get(0), RowClick.SINGLE);
        panel.clickRow(ids.get(2), RowClick.TOGGLE);

        assertThat(panel.selectedProbe()).contains(ids.get(2));
    }
}
