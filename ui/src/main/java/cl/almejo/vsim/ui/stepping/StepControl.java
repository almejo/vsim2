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
    /** The text of the tooltip now, without its key and reason: two long names may be shortened to the same one. */
    private String shownInFull;

    StepControl(String nameKey, String icon, Runnable step) {
        String name = Messages.text(nameKey);
        this.shownInFull = name;
        this.action = Actions.of(name, step);
        action.putValue(Action.SHORT_DESCRIPTION, name); // the tooltip the reason is added to
        Icons.install(action, icon); // 16 px in the menu, 24 px in the toolbar
    }

    Action action() {
        return action;
    }

    /**
     * A name that follows what the control is about now («Avanzar hasta que cambie «Lleno»»): {@code name} for the
     * menu, {@code inFull} for the tooltip, which has room for a long one.
     */
    void rename(String name, String inFull) {
        if (!name.equals(action.getValue(Action.NAME)) || !inFull.equals(shownInFull)) {
            shownInFull = inFull;
            action.putValue(Action.NAME, name);
            AcceleratorTooltip.retext(action, inFull);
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
