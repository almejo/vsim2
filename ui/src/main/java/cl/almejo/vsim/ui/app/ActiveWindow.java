package cl.almejo.vsim.ui.app;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.beans.PropertyChangeListener;

/** Whether the user is at the window of a component, and when they leave it (for a dialog or another application). */
public final class ActiveWindow {

    private static final String PROPERTY = "activeWindow";

    private ActiveWindow() {
    }

    /** Whether {@code component} is on screen (its tab is the shown one) in the active window. */
    public static boolean shows(Component component) {
        Window window = SwingUtilities.getWindowAncestor(component);
        return window != null && window.isActive() && component.isShowing();
    }

    /**
     * Runs {@code whenDeactivated} each time the active window becomes one that is not {@code component}'s, until the
     * returned runnable ends it.
     */
    public static Runnable onDeactivated(Component component, Runnable whenDeactivated) {
        KeyboardFocusManager focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        PropertyChangeListener listener = event -> {
            if (event.getNewValue() != SwingUtilities.getWindowAncestor(component)) {
                whenDeactivated.run();
            }
        };
        focusManager.addPropertyChangeListener(PROPERTY, listener);
        return () -> focusManager.removePropertyChangeListener(PROPERTY, listener);
    }
}
