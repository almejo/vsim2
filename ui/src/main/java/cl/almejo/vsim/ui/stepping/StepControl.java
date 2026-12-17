package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.ui.actions.AcceleratorTooltip;
import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.actions.StepReasons;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.icons.Icons;

import javax.swing.Action;
import java.util.Optional;

/**
 * The action of one step forward or backward, shared by its menu item, its toolbar button and its key: off with its
 * reason in the tooltip ({@link StepReasons}), never hidden.
 */
final class StepControl {

    private final Action action;
    /** The reason the tooltip says now, so it is rewritten when it changes while the action stays off. */
    private Optional<String> shownReason = Optional.empty();

    StepControl(String nameKey, String icon, Runnable step) {
        String name = Messages.text(nameKey);
        this.action = Actions.of(name, step);
        action.putValue(Action.SHORT_DESCRIPTION, name); // the tooltip the reason is added to
        Icons.install(action, icon); // 16 px in the menu, 24 px in the toolbar
    }

    Action action() {
        return action;
    }

    /** A name that follows what the control is about now («Avanzar hasta que cambie «Lleno»»): menu and tooltip. */
    void rename(String name) {
        if (!name.equals(action.getValue(Action.NAME))) {
            action.putValue(Action.NAME, name);
            AcceleratorTooltip.retext(action, name);
        }
    }

    /** On when {@code reason} is empty; else off, saying it. */
    void enableUnless(Optional<String> reason) {
        action.setEnabled(reason.isEmpty());
        if (!reason.equals(shownReason)) {
            shownReason = reason;
            Actions.disabledBecause(action, () -> reason.orElse(""));
        }
    }
}
