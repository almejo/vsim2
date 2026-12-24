package cl.almejo.vsim.ui.background;

import java.awt.Component;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.util.function.Consumer;

/**
 * Tells whether a component is on screen: the front tab of its window. Minimizing the window, covering it or leaving
 * it without the focus changes nothing.
 */
public final class ShownOnScreen {

    private ShownOnScreen() {
    }

    /**
     * Tells {@code told} whether {@code component} is on screen, now and every time it changes. The returned runnable
     * stops watching and tells that it is not.
     */
    public static Runnable watch(Component component, Consumer<Boolean> told) {
        HierarchyListener listener = event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                told.accept(component.isShowing());
            }
        };
        component.addHierarchyListener(listener);
        told.accept(component.isShowing());
        return () -> {
            component.removeHierarchyListener(listener);
            told.accept(false);
        };
    }
}
