package cl.almejo.vsim.ui.shortcuts;

import javax.swing.KeyStroke;
import java.awt.AWTKeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Set;

/**
 * The keys every field, list, tree and dialog takes the same way (Enter, Esc, Tab, Space, the arrows, Delete, the
 * editing keys with the menu modifier). Never user-changeable and never in Atajos: they are the toolkit's, not the
 * editor's. Each stroke is declared once, here; the keys of one panel are in {@link FixedKeys} and its siblings, which
 * point at these. The ones with the menu modifier ({@link ShortcutCatalog#menuMask()}) read it when the class loads,
 * which is safe headless.
 */
public final class StandardKeys {

    private static final int MENU = ShortcutCatalog.menuMask();
    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK;

    public static final KeyStroke ENTER = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
    public static final KeyStroke SHIFT_ENTER = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, SHIFT);
    public static final KeyStroke ESCAPE = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
    public static final KeyStroke TAB = KeyStroke.getKeyStroke(KeyEvent.VK_TAB, 0);
    public static final KeyStroke SHIFT_TAB = KeyStroke.getKeyStroke(KeyEvent.VK_TAB, SHIFT);
    public static final KeyStroke SPACE = KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0);
    public static final KeyStroke BACK_SPACE = KeyStroke.getKeyStroke(KeyEvent.VK_BACK_SPACE, 0);
    public static final KeyStroke DELETE = KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0);
    public static final KeyStroke INSERT = KeyStroke.getKeyStroke(KeyEvent.VK_INSERT, 0);

    /** Tab and Shift+Tab as the window's focus traversal keys take them: the set Swing wants for a traversal. */
    public static final Set<AWTKeyStroke> FORWARD_TRAVERSAL = Set.of(TAB);
    public static final Set<AWTKeyStroke> BACKWARD_TRAVERSAL = Set.of(SHIFT_TAB);

    public static final KeyStroke UP = KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0);
    public static final KeyStroke DOWN = KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0);
    public static final KeyStroke LEFT = KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0);
    public static final KeyStroke RIGHT = KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0);
    public static final KeyStroke SHIFT_UP = KeyStroke.getKeyStroke(KeyEvent.VK_UP, SHIFT);
    public static final KeyStroke SHIFT_DOWN = KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, SHIFT);
    public static final KeyStroke SHIFT_LEFT = KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, SHIFT);
    public static final KeyStroke SHIFT_RIGHT = KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, SHIFT);
    public static final KeyStroke KEYPAD_UP = KeyStroke.getKeyStroke(KeyEvent.VK_KP_UP, 0);
    public static final KeyStroke KEYPAD_DOWN = KeyStroke.getKeyStroke(KeyEvent.VK_KP_DOWN, 0);
    public static final KeyStroke KEYPAD_LEFT = KeyStroke.getKeyStroke(KeyEvent.VK_KP_LEFT, 0);
    public static final KeyStroke KEYPAD_RIGHT = KeyStroke.getKeyStroke(KeyEvent.VK_KP_RIGHT, 0);
    public static final KeyStroke PAGE_UP = KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_UP, 0);
    public static final KeyStroke PAGE_DOWN = KeyStroke.getKeyStroke(KeyEvent.VK_PAGE_DOWN, 0);
    public static final KeyStroke HOME = KeyStroke.getKeyStroke(KeyEvent.VK_HOME, 0);
    public static final KeyStroke END = KeyStroke.getKeyStroke(KeyEvent.VK_END, 0);

    /** The digits of a table that takes 0 and 1 (the top row and the keypad). */
    public static final KeyStroke ZERO = KeyStroke.getKeyStroke(KeyEvent.VK_0, 0);
    public static final KeyStroke ZERO_ON_KEYPAD = KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD0, 0);
    public static final KeyStroke ONE = KeyStroke.getKeyStroke(KeyEvent.VK_1, 0);
    public static final KeyStroke ONE_ON_KEYPAD = KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD1, 0);

    /** The editing keys of a field or a table, with the platform's menu modifier (⌘ on macOS). */
    public static final KeyStroke UNDO = KeyStroke.getKeyStroke(KeyEvent.VK_Z, MENU);
    public static final KeyStroke REDO_WITH_SHIFT = KeyStroke.getKeyStroke(KeyEvent.VK_Z, MENU | SHIFT);
    public static final KeyStroke REDO = KeyStroke.getKeyStroke(KeyEvent.VK_Y, MENU);
    public static final KeyStroke COPY = KeyStroke.getKeyStroke(KeyEvent.VK_C, MENU);
    public static final KeyStroke PASTE = KeyStroke.getKeyStroke(KeyEvent.VK_V, MENU);
    public static final KeyStroke SELECT_ALL = KeyStroke.getKeyStroke(KeyEvent.VK_A, MENU);
    public static final KeyStroke FIND = KeyStroke.getKeyStroke(KeyEvent.VK_F, MENU);

    private StandardKeys() {
    }
}
