package cl.almejo.vsim.ui.search;

import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import static org.assertj.core.api.Assertions.assertThat;

/** The search field swallows the undo keys, so the editor's undo never runs while typing a query. */
class SearchFieldKeysTest {

    @Test
    void theUndoAndRedoKeysAreBoundToANoOp() {
        SearchField field = new SearchField("");
        int ctrl = InputEvent.CTRL_DOWN_MASK;

        Object undo = field.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl));
        Object redo = field.getInputMap(JComponent.WHEN_FOCUSED)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl | InputEvent.SHIFT_DOWN_MASK));

        assertThat(undo).isEqualTo("search.ignoreUndo").isEqualTo(redo);
        assertThat(field.getActionMap().get(undo)).isNotNull();
    }
}
