package cl.almejo.vsim.ui.shortcuts;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

/**
 * The fixed keys of the machine diagram and its panels (not in Atajos, not changeable; see {@link FixedKeys}). The
 * test table's keys are the standard ones ({@link StandardKeys}: arrows, 0, 1, Space, Supr, Insert).
 */
public final class MachineKeys {

    // Read-only diagram viewer: the typed characters «+», «=», «-» and «0» (any layout) and the keypad's keys

    public static final KeyStroke VIEWER_ZOOM_IN_PLUS = KeyStroke.getKeyStroke('+');
    public static final KeyStroke VIEWER_ZOOM_IN_EQUALS = KeyStroke.getKeyStroke('=');
    public static final KeyStroke VIEWER_ZOOM_IN_KEYPAD = KeyStroke.getKeyStroke(KeyEvent.VK_ADD, 0);
    public static final KeyStroke VIEWER_ZOOM_OUT_MINUS = KeyStroke.getKeyStroke('-');
    public static final KeyStroke VIEWER_ZOOM_OUT_KEYPAD = KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, 0);
    public static final KeyStroke VIEWER_FIT_ALL_ZERO = KeyStroke.getKeyStroke('0');
    public static final KeyStroke VIEWER_FIT_ALL_KEYPAD = StandardKeys.ZERO_ON_KEYPAD;

    // Pins list: Alt+↑ and Alt+↓ move the pin of the field

    public static final KeyStroke MOVE_PIN_UP = KeyStroke.getKeyStroke(KeyEvent.VK_UP, InputEvent.ALT_DOWN_MASK);
    public static final KeyStroke MOVE_PIN_DOWN = KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, InputEvent.ALT_DOWN_MASK);

    private MachineKeys() {
    }
}
