package cl.almejo.vsim.ui.shortcuts;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

/**
 * The keys of one panel or window that are fixed: they are not entries of {@link ShortcutCatalog#entries()}, never
 * appear in Atajos and the user cannot change them. Grouped by panel; a key that is the same as a standard one points
 * at {@link StandardKeys} (the plain Enter, Esc, arrows… of a field are used from there, not repeated here). The
 * diagram's and the machine tests' keys are in {@link MachineKeys}. Strokes with the menu modifier read it when the
 * class loads ({@link ShortcutCatalog#menuMask()}, safe headless).
 */
public final class FixedKeys {

    private static final int MENU = ShortcutCatalog.menuMask();
    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK;

    // Window and its tabs

    /** Ctrl+AvPág / Ctrl+RePág: the other keys of «Pestaña siguiente / anterior» (Ctrl on every platform). */
    public static final KeyStroke NEXT_TAB_PAGE = KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN,
            InputEvent.CTRL_DOWN_MASK);
    public static final KeyStroke PREVIOUS_TAB_PAGE = KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP,
            InputEvent.CTRL_DOWN_MASK);
    /** The zoom keys a menu accelerator cannot hold (one stroke each): «+» on other layouts and the keypad. */
    public static final KeyStroke ZOOM_IN_PLUS = KeyStroke.getKeyStroke(KeyEvent.VK_PLUS, MENU);
    public static final KeyStroke ZOOM_IN_KEYPAD = KeyStroke.getKeyStroke(KeyEvent.VK_ADD, MENU);
    public static final KeyStroke ZOOM_IN_SHIFT_EQUALS = KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, MENU | SHIFT);
    public static final KeyStroke ZOOM_OUT_KEYPAD = KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, MENU);
    public static final KeyStroke ZOOM_RESET_KEYPAD = KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD0, MENU);
    /** Retroceso deletes on the canvas and on the diagram as Supr does, whatever key «Borrar» is given. */
    public static final KeyStroke DELETE_ALIAS = StandardKeys.BACK_SPACE;
    /** Swing's own «toggle focus» key of the split panes, which «Avanzar N t» must not lose. */
    public static final KeyStroke SWING_FOCUS_TOGGLE = KeyStroke.getKeyStroke(KeyEvent.VK_F6, 0);
    /** The arrow of a split button opens its menu with the focus on it. */
    public static final KeyStroke OPEN_SPLIT_BUTTON_MENU = KeyStroke.getKeyStroke(KeyEvent.VK_DOWN,
            InputEvent.ALT_DOWN_MASK);
    /** The context menu of the palette's tree, by keyboard (Shift+F10 and the menu key). */
    public static final KeyStroke SHIFT_F10 = KeyStroke.getKeyStroke(KeyEvent.VK_F10, SHIFT);
    public static final KeyStroke CONTEXT_MENU = KeyStroke.getKeyStroke(KeyEvent.VK_CONTEXT_MENU, 0);
    /** Preferencias: Ctrl/⌘+F goes to the search box. */
    public static final KeyStroke PREFERENCES_SEARCH = StandardKeys.FIND;

    // Waveforms

    /** Supr and Retroceso remove the selected rows, Ctrl/⌘+A selects every row, Esc cancels or selects none. */
    public static final KeyStroke WAVEFORM_REMOVE_ROWS = StandardKeys.DELETE;
    public static final KeyStroke WAVEFORM_REMOVE_ROWS_WITH_BACK_SPACE = StandardKeys.BACK_SPACE;
    public static final KeyStroke WAVEFORM_SELECT_EVERY_ROW = StandardKeys.SELECT_ALL;
    public static final KeyStroke WAVEFORM_ESCAPE = StandardKeys.ESCAPE;
    /** ← and → jump the cursor to the previous and the next edge, with the plot focused. */
    public static final KeyStroke WAVEFORM_PREVIOUS_EDGE = StandardKeys.LEFT;
    public static final KeyStroke WAVEFORM_NEXT_EDGE = StandardKeys.RIGHT;

    // Shape editor (the appearance editor of a component)

    /** The letter of a tool or of the magnet, a plain key on the editor's canvas («V», «L», «M»…). */
    public static final KeyStroke SHAPE_MAGNET = shapeKey("M");
    public static final KeyStroke SHAPE_DUPLICATE = KeyStroke.getKeyStroke(KeyEvent.VK_D, MENU);

    // Memory editor

    public static final KeyStroke MEMORY_GO_TO = KeyStroke.getKeyStroke(KeyEvent.VK_G, MENU);
    public static final KeyStroke MEMORY_FIND_NEXT = KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0);
    public static final KeyStroke MEMORY_FIND_PREVIOUS = KeyStroke.getKeyStroke(KeyEvent.VK_F3, SHIFT);

    // Karnaugh table (the solution wizard's table of values)

    /** X (also upper-case) writes a «don't care». */
    public static final KeyStroke KARNAUGH_DONT_CARE = KeyStroke.getKeyStroke(KeyEvent.VK_X, 0);
    public static final KeyStroke KARNAUGH_DONT_CARE_UPPER_CASE = KeyStroke.getKeyStroke(KeyEvent.VK_X, SHIFT);

    // News and tips: the keys a text names that are not in the catalog

    /** The question mark that opens the shortcut sheet (the typed character, whatever the layout). */
    public static final KeyStroke QUESTION_MARK = KeyStroke.getKeyStroke('?');
    public static final KeyStroke ALT_KEY = KeyStroke.getKeyStroke(KeyEvent.VK_ALT, 0);
    public static final KeyStroke SHIFT_KEY = KeyStroke.getKeyStroke(KeyEvent.VK_SHIFT, 0);

    private FixedKeys() {
    }

    /**
     * The key of a tool of the shape editor, given by its letter («V»): the plain key, not the typed character.
     *
     * @throws IllegalArgumentException when {@code letter} is not exactly one letter
     */
    public static KeyStroke shapeKey(String letter) {
        if (letter.length() != 1 || !Character.isLetter(letter.charAt(0))) {
            throw new IllegalArgumentException("A shape tool key is one letter, not «" + letter + "»");
        }
        return KeyStroke.getKeyStroke(KeyEvent.getExtendedKeyCodeForChar(Character.toUpperCase(letter.charAt(0))), 0);
    }

    /** The key a text calls «Ctrl»: Control, or Command (⌘) on macOS where the menu modifier is Meta. */
    public static KeyStroke menuModifierKey() {
        return KeyStroke.getKeyStroke(ShortcutCatalog.menuMask() == InputEvent.META_DOWN_MASK
                ? KeyEvent.VK_META : KeyEvent.VK_CONTROL, 0);
    }
}
