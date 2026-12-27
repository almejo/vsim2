package cl.almejo.vsim.ui.app;

import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import java.awt.DefaultKeyboardFocusManager;

import static org.assertj.core.api.Assertions.assertThat;

/** Leaving the window of a component, with a focus manager that says which window is active (tests show none). */
class ActiveWindowTest {

    private static final class FakeFocus extends DefaultKeyboardFocusManager {

        void activeWindowChanges(Object before, Object now) {
            firePropertyChange("activeWindow", before, now);
        }
    }

    private final FakeFocus focus = new FakeFocus();
    private final Object other = new Object();
    private Object own = new Object();
    private int times;
    private final Runnable end = ActiveWindow.onDeactivated(focus, () -> own, () -> times++);

    @Test
    void goingToAnotherWindowOrToAnotherApplicationLeaves() {
        focus.activeWindowChanges(own, other);
        assertThat(times).isEqualTo(1);

        focus.activeWindowChanges(own, null);
        assertThat(times).isEqualTo(2);
    }

    @Test
    void comingBackDoesNotLeave() {
        focus.activeWindowChanges(other, own);

        assertThat(times).isZero();
    }

    @Test
    void afterMovingToAnotherWindowThatOneIsItsOwn() {
        Object before = own;
        own = other;

        focus.activeWindowChanges(before, other);
        assertThat(times).isZero();

        focus.activeWindowChanges(other, before);
        assertThat(times).isEqualTo(1);
    }

    @Test
    void onceEndedNothingIsTold() {
        end.run();

        focus.activeWindowChanges(own, other);

        assertThat(times).isZero();
    }

    @Test
    void aComponentInNoWindowIsNotShown() {
        assertThat(ActiveWindow.shows(new JPanel())).isFalse();
    }
}
