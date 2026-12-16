package cl.almejo.vsim.ui.shortcuts;

import org.junit.jupiter.api.Test;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The fixed and standard keys, written out: what each constant is, as the panels bound it before they moved here. */
class FixedKeysTest {

    private static final int CTRL = InputEvent.CTRL_DOWN_MASK; // the menu modifier, headless
    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK;

    private static KeyStroke pressed(int keyCode, int modifiers) {
        return KeyStroke.getKeyStroke(keyCode, modifiers);
    }

    /**
     * These constants are a panel's own keys: they do not follow the catalog when the user rebinds an action, and they
     * stay as they are if a default of the catalog changes. They are the same stroke as a default today, so this test
     * names which ones: when a default changes, the test fails and someone decides if the panel's key (and its help
     * text) should change too.
     */
    @Test
    void aShapeToolKeyIsOneLetterAndNothingElse() {
        assertThatThrownBy(() -> FixedKeys.shapeKey("ctrl X")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FixedKeys.shapeKey("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FixedKeys.shapeKey("1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theFixedKeysThatEqualADefaultOfTheCatalogAreTheseAndNoOther() {
        assertThat(StandardKeys.UNDO).isEqualTo(ShortcutCatalog.defaultStroke("edit.undo"));
        assertThat(StandardKeys.REDO_WITH_SHIFT).isEqualTo(ShortcutCatalog.defaultStroke("edit.redo"));
        assertThat(StandardKeys.COPY).isEqualTo(ShortcutCatalog.defaultStroke("edit.copy"));
        assertThat(StandardKeys.PASTE).isEqualTo(ShortcutCatalog.defaultStroke("edit.paste"));
        assertThat(StandardKeys.SELECT_ALL).isEqualTo(ShortcutCatalog.defaultStroke("edit.selectAll"));
        assertThat(StandardKeys.FIND).isEqualTo(ShortcutCatalog.defaultStroke("edit.find"));
        assertThat(FixedKeys.SHAPE_DUPLICATE).isEqualTo(ShortcutCatalog.defaultStroke("edit.duplicate"));
        assertThat(FixedKeys.MEMORY_FIND_NEXT).isEqualTo(ShortcutCatalog.defaultStroke("edit.findNext"));
        assertThat(FixedKeys.MEMORY_FIND_PREVIOUS).isEqualTo(ShortcutCatalog.defaultStroke("edit.findPrevious"));
        assertThat(StandardKeys.REDO).as("Ctrl+Y is a second redo key of the fields, not the catalog's")
                .isNotEqualTo(ShortcutCatalog.defaultStroke("edit.redo"));
    }

    @Test
    void theStandardKeysArePlainPressesOfTheirKeys() {
        assertThat(StandardKeys.ENTER).isEqualTo(pressed(KeyEvent.VK_ENTER, 0));
        assertThat(StandardKeys.SHIFT_ENTER).isEqualTo(pressed(KeyEvent.VK_ENTER, SHIFT));
        assertThat(StandardKeys.ESCAPE).isEqualTo(pressed(KeyEvent.VK_ESCAPE, 0));
        assertThat(StandardKeys.TAB).isEqualTo(pressed(KeyEvent.VK_TAB, 0));
        assertThat(StandardKeys.SHIFT_TAB).isEqualTo(pressed(KeyEvent.VK_TAB, SHIFT));
        assertThat(StandardKeys.SPACE).isEqualTo(pressed(KeyEvent.VK_SPACE, 0));
        assertThat(StandardKeys.BACK_SPACE).isEqualTo(pressed(KeyEvent.VK_BACK_SPACE, 0));
        assertThat(StandardKeys.DELETE).isEqualTo(pressed(KeyEvent.VK_DELETE, 0));
        assertThat(StandardKeys.INSERT).isEqualTo(pressed(KeyEvent.VK_INSERT, 0));
        assertThat(StandardKeys.SHIFT_LEFT).isEqualTo(pressed(KeyEvent.VK_LEFT, SHIFT));
        assertThat(StandardKeys.KEYPAD_UP).isEqualTo(pressed(KeyEvent.VK_KP_UP, 0));
        assertThat(StandardKeys.PAGE_DOWN).isEqualTo(pressed(KeyEvent.VK_PAGE_DOWN, 0));
        assertThat(StandardKeys.HOME).isEqualTo(pressed(KeyEvent.VK_HOME, 0));
        assertThat(StandardKeys.ZERO_ON_KEYPAD).isEqualTo(pressed(KeyEvent.VK_NUMPAD0, 0));
        assertThat(StandardKeys.ONE).isEqualTo(pressed(KeyEvent.VK_1, 0));
    }

    @Test
    void theEditingKeysTakeTheMenuModifier() {
        assertThat(StandardKeys.UNDO).isEqualTo(pressed(KeyEvent.VK_Z, CTRL));
        assertThat(StandardKeys.REDO_WITH_SHIFT).isEqualTo(pressed(KeyEvent.VK_Z, CTRL | SHIFT));
        assertThat(StandardKeys.REDO).isEqualTo(pressed(KeyEvent.VK_Y, CTRL));
        assertThat(StandardKeys.COPY).isEqualTo(pressed(KeyEvent.VK_C, CTRL));
        assertThat(StandardKeys.PASTE).isEqualTo(pressed(KeyEvent.VK_V, CTRL));
        assertThat(StandardKeys.SELECT_ALL).isEqualTo(pressed(KeyEvent.VK_A, CTRL));
        assertThat(StandardKeys.FIND).isEqualTo(pressed(KeyEvent.VK_F, CTRL));
    }

    @Test
    void theWindowKeysAreTheOnesTheEditorBoundBefore() {
        assertThat(FixedKeys.NEXT_TAB_PAGE).as("Ctrl on every platform")
                .isEqualTo(pressed(KeyEvent.VK_PAGE_DOWN, CTRL));
        assertThat(FixedKeys.PREVIOUS_TAB_PAGE).isEqualTo(pressed(KeyEvent.VK_PAGE_UP, CTRL));
        assertThat(FixedKeys.ZOOM_IN_PLUS).isEqualTo(pressed(KeyEvent.VK_PLUS, CTRL));
        assertThat(FixedKeys.ZOOM_IN_KEYPAD).isEqualTo(pressed(KeyEvent.VK_ADD, CTRL));
        assertThat(FixedKeys.ZOOM_IN_SHIFT_EQUALS).isEqualTo(pressed(KeyEvent.VK_EQUALS, CTRL | SHIFT));
        assertThat(FixedKeys.ZOOM_OUT_KEYPAD).isEqualTo(pressed(KeyEvent.VK_SUBTRACT, CTRL));
        assertThat(FixedKeys.ZOOM_RESET_KEYPAD).isEqualTo(pressed(KeyEvent.VK_NUMPAD0, CTRL));
        assertThat(FixedKeys.DELETE_ALIAS).isEqualTo(pressed(KeyEvent.VK_BACK_SPACE, 0));
        assertThat(FixedKeys.SWING_FOCUS_TOGGLE).isEqualTo(pressed(KeyEvent.VK_F6, 0));
        assertThat(FixedKeys.OPEN_SPLIT_BUTTON_MENU).isEqualTo(pressed(KeyEvent.VK_DOWN, InputEvent.ALT_DOWN_MASK));
        assertThat(FixedKeys.SHIFT_F10).isEqualTo(pressed(KeyEvent.VK_F10, SHIFT));
        assertThat(FixedKeys.CONTEXT_MENU).isEqualTo(pressed(KeyEvent.VK_CONTEXT_MENU, 0));
    }

    @Test
    void thePanelKeysAreTheOnesThePanelsBoundBefore() {
        assertThat(FixedKeys.WAVEFORM_REMOVE_ROWS).isEqualTo(pressed(KeyEvent.VK_DELETE, 0));
        assertThat(FixedKeys.WAVEFORM_SELECT_EVERY_ROW).isEqualTo(pressed(KeyEvent.VK_A, CTRL));
        assertThat(FixedKeys.WAVEFORM_PREVIOUS_EDGE).isEqualTo(pressed(KeyEvent.VK_LEFT, 0));
        assertThat(FixedKeys.WAVEFORM_NEXT_EDGE).isEqualTo(pressed(KeyEvent.VK_RIGHT, 0));
        assertThat(FixedKeys.SHAPE_DUPLICATE).isEqualTo(pressed(KeyEvent.VK_D, CTRL));
        assertThat(FixedKeys.SHAPE_MAGNET).isEqualTo(pressed(KeyEvent.VK_M, 0));
        assertThat(FixedKeys.shapeKey("V")).isEqualTo(pressed(KeyEvent.VK_V, 0));
        assertThat(FixedKeys.shapeKey("v")).isEqualTo(pressed(KeyEvent.VK_V, 0));
        assertThat(FixedKeys.MEMORY_GO_TO).isEqualTo(pressed(KeyEvent.VK_G, CTRL));
        assertThat(FixedKeys.MEMORY_FIND_NEXT).isEqualTo(pressed(KeyEvent.VK_F3, 0));
        assertThat(FixedKeys.MEMORY_FIND_PREVIOUS).isEqualTo(pressed(KeyEvent.VK_F3, SHIFT));
        assertThat(FixedKeys.KARNAUGH_DONT_CARE_UPPER_CASE).isEqualTo(pressed(KeyEvent.VK_X, SHIFT));
        assertThat(MachineKeys.MOVE_PIN_UP).isEqualTo(pressed(KeyEvent.VK_UP, InputEvent.ALT_DOWN_MASK));
        assertThat(MachineKeys.MOVE_PIN_DOWN).isEqualTo(pressed(KeyEvent.VK_DOWN, InputEvent.ALT_DOWN_MASK));
    }

    @Test
    void theTypedCharactersAreTypedStrokesNotPresses() {
        assertThat(FixedKeys.QUESTION_MARK).isEqualTo(KeyStroke.getKeyStroke('?'));
        assertThat(MachineKeys.VIEWER_ZOOM_IN_PLUS).isEqualTo(KeyStroke.getKeyStroke('+'));
        assertThat(MachineKeys.VIEWER_ZOOM_IN_EQUALS).isEqualTo(KeyStroke.getKeyStroke('='));
        assertThat(MachineKeys.VIEWER_ZOOM_OUT_MINUS).isEqualTo(KeyStroke.getKeyStroke('-'));
        assertThat(MachineKeys.VIEWER_FIT_ALL_ZERO).isEqualTo(KeyStroke.getKeyStroke('0'));
        assertThat(MachineKeys.VIEWER_ZOOM_IN_KEYPAD).isEqualTo(pressed(KeyEvent.VK_ADD, 0));
        assertThat(MachineKeys.VIEWER_ZOOM_OUT_KEYPAD).isEqualTo(pressed(KeyEvent.VK_SUBTRACT, 0));
        assertThat(MachineKeys.VIEWER_FIT_ALL_KEYPAD).isEqualTo(pressed(KeyEvent.VK_NUMPAD0, 0));
        assertThat(List.of(FixedKeys.QUESTION_MARK, MachineKeys.VIEWER_ZOOM_IN_PLUS))
                .allSatisfy(stroke -> assertThat(stroke.getKeyEventType()).isEqualTo(KeyEvent.KEY_TYPED));
    }

    @Test
    void theNewsKeycapsNameTheMenuModifierAndTheModifierKeys() {
        assertThat(FixedKeys.menuModifierKey()).isEqualTo(pressed(KeyEvent.VK_CONTROL, 0));
        assertThat(FixedKeys.ALT_KEY).isEqualTo(pressed(KeyEvent.VK_ALT, 0));
        assertThat(FixedKeys.SHIFT_KEY).isEqualTo(pressed(KeyEvent.VK_SHIFT, 0));
    }

    @Test
    void theReservedKeysOfAtajosAreTheOnesTheUserCannotTake() {
        for (KeyStroke reserved : List.of(StandardKeys.ESCAPE, StandardKeys.ENTER, StandardKeys.SPACE,
                StandardKeys.TAB, StandardKeys.SHIFT_TAB, StandardKeys.BACK_SPACE, FixedKeys.ZOOM_IN_PLUS,
                FixedKeys.ZOOM_IN_KEYPAD, FixedKeys.ZOOM_OUT_KEYPAD, FixedKeys.ZOOM_RESET_KEYPAD,
                FixedKeys.ZOOM_IN_SHIFT_EQUALS)) {
            assertThat(KeyBindings.isReserved(reserved)).as(reserved.toString()).isTrue();
        }
    }
}
