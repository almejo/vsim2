package cl.almejo.vsim.ui.panels;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.theme.ThemeColors;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleAction;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.Objects;

/**
 * What custom painted components need to be read and used like Swing's own: an accessible context with the role a
 * screen reader announces, and, for one the user presses (a step of a bar, a picture that enlarges), the keys, the
 * screen reader's action and the focus ring of a button. A component returns these from its
 * {@code getAccessibleContext()} (Swing's {@code AccessibleJComponent}, made here once instead of in each class).
 */
public final class Accessibles {

    private static final String PRESS = "press";
    private static final float FOCUS_RING_WIDTH = 2f;

    private Accessibles() {
    }

    /** {@code component}'s accessible context, announced as {@code role}. */
    public static AccessibleContext withRole(JComponent component, AccessibleRole role) {
        return new WithRole(component, role);
    }

    /** {@code component}'s accessible context as a push button whose one action, «click», runs {@code press}. */
    public static AccessibleContext pushButton(JComponent component, Runnable press) {
        return new PushButton(component, press);
    }

    /**
     * {@code component} takes the focus, Enter and the space bar run {@code press} while it has it (as a button's),
     * and it repaints when the focus comes or goes, for its {@link #paintFocusRing}.
     */
    public static void pressWithKeys(JComponent component, Runnable press) {
        Objects.requireNonNull(press, "press");
        component.setFocusable(true);
        InputMap keys = component.getInputMap(JComponent.WHEN_FOCUSED);
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), PRESS);
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), PRESS);
        component.getActionMap().put(PRESS, Actions.unnamed(press));
        component.addFocusListener(FocusEvents.onGained(component::repaint));
        component.addFocusListener(FocusEvents.onLost(component::repaint));
    }

    /** The theme's focus ring around {@code component}'s edge while it has the focus; read at paint time. */
    public static void paintFocusRing(Graphics2D painter, JComponent component) {
        if (!component.hasFocus()) {
            return;
        }
        float width = Math.max(1f, UIScale.scale(FOCUS_RING_WIDTH));
        int inset = Math.round(width / 2f);
        painter.setColor(ThemeColors.ui("Component.focusColor", Color.BLUE));
        painter.setStroke(new BasicStroke(width));
        painter.drawRect(inset, inset, component.getWidth() - 2 * inset - 1, component.getHeight() - 2 * inset - 1);
    }

    private static final class WithRole extends JComponent.AccessibleJComponent {

        private final AccessibleRole role;

        WithRole(JComponent component, AccessibleRole role) {
            component.super();
            this.role = Objects.requireNonNull(role, "role");
        }

        @Override
        public AccessibleRole getAccessibleRole() {
            return role;
        }
    }

    private static final class PushButton extends JComponent.AccessibleJComponent implements AccessibleAction {

        private final Runnable press;

        PushButton(JComponent component, Runnable press) {
            component.super();
            this.press = Objects.requireNonNull(press, "press");
        }

        @Override
        public AccessibleRole getAccessibleRole() {
            return AccessibleRole.PUSH_BUTTON;
        }

        @Override
        public AccessibleAction getAccessibleAction() {
            return this;
        }

        @Override
        public int getAccessibleActionCount() {
            return 1;
        }

        @Override
        public String getAccessibleActionDescription(int index) {
            return index == 0 ? AccessibleAction.CLICK : null;
        }

        @Override
        public boolean doAccessibleAction(int index) {
            if (index != 0) {
                return false;
            }
            press.run();
            return true;
        }
    }
}
