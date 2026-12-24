package cl.almejo.vsim.ui.background;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A component coming on screen and leaving it, and the reason that follows it. */
class ShownOnScreenTest {

    /** A panel the test puts on screen by hand: no window is shown in the tests. */
    private static final class HandShownPanel extends JPanel {
        private boolean onScreen;

        @Override
        public boolean isShowing() {
            return onScreen;
        }

        private void putOnScreen(boolean now) {
            onScreen = now;
            for (HierarchyListener listener : getHierarchyListeners()) {
                listener.hierarchyChanged(new HierarchyEvent(this, HierarchyEvent.HIERARCHY_CHANGED, this, this,
                        HierarchyEvent.SHOWING_CHANGED));
            }
        }
    }

    private final HandShownPanel panel = new HandShownPanel();
    private final List<Boolean> told = new ArrayList<>();

    @Test
    void itTellsNowEveryChangeAndTheEnd() {
        Runnable stop = ShownOnScreen.watch(panel, told::add);
        panel.putOnScreen(true);

        stop.run();
        panel.putOnScreen(false);

        assertThat(told).containsExactly(false, true, false);
        assertThat(panel.getHierarchyListeners()).isEmpty();
    }

    @Test
    void theReasonIsGivenOnceAndTakenBackOnce() {
        List<String> reasons = new ArrayList<>();
        ViewReason reason = new ViewReason(() -> {
            reasons.add("given");
            return () -> reasons.add("taken back");
        });

        List.of(false, true, true, false, false, true).forEach(reason::setShown);

        assertThat(reasons).containsExactly("given", "taken back", "given");
    }
}
