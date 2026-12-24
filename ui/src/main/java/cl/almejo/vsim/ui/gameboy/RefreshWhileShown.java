package cl.almejo.vsim.ui.gameboy;

import javax.swing.JComponent;
import javax.swing.Timer;
import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;

/**
 * Runs a refresh every so many milliseconds while a component is on screen, and stops when it leaves: what keeps an
 * inspector's live face or table following the simulation without a timer left running behind a closed panel.
 */
public final class RefreshWhileShown implements AncestorListener {

    private final Timer timer;

    private RefreshWhileShown(int milliseconds, Runnable refresh) {
        timer = new Timer(milliseconds, event -> refresh.run());
    }

    /** Calls {@code refresh} every {@code milliseconds} on the EDT while {@code component} is shown. */
    public static void attach(JComponent component, int milliseconds, Runnable refresh) {
        component.addAncestorListener(new RefreshWhileShown(milliseconds, refresh));
    }

    @Override
    public void ancestorAdded(AncestorEvent event) {
        timer.start();
    }

    @Override
    public void ancestorRemoved(AncestorEvent event) {
        timer.stop();
    }

    @Override
    public void ancestorMoved(AncestorEvent event) {
        // only being shown or not counts
    }
}
