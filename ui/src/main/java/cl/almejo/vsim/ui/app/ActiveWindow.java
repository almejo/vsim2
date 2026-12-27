package cl.almejo.vsim.ui.app;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.beans.PropertyChangeListener;
import java.util.function.Supplier;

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
        return onDeactivated(KeyboardFocusManager.getCurrentKeyboardFocusManager(),
                () -> SwingUtilities.getWindowAncestor(component), whenDeactivated);
    }

    /** The same for {@code ownWindow}, asked each time: a tab may move to another window. Tests have no windows. */
    static Runnable onDeactivated(KeyboardFocusManager focusManager, Supplier<?> ownWindow, Runnable whenDeactivated) {
        PropertyChangeListener listener = event -> {
            if (event.getNewValue() != ownWindow.get()) {
                whenDeactivated.run();
            }
        };
        focusManager.addPropertyChangeListener(PROPERTY, listener);
        return () -> focusManager.removePropertyChangeListener(PROPERTY, listener);
    }
}
