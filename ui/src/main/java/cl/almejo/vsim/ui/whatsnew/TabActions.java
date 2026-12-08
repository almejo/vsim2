package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.shortcuts.ShortcutsExtension;
import cl.almejo.vsim.ui.window.EditorView;

import javax.swing.Action;
import java.awt.event.ActionEvent;

/** Runs an action of a tab by its shortcut catalog id, as its menu item would: what a tip's and a page's try opens. */
final class TabActions {

    private TabActions() {
    }

    /**
     * Runs the action {@code actionId} of {@code tab} when the tab has it and it is enabled.
     *
     * @return whether the tab has such an action (enabled or not)
     */
    static boolean run(EditorView tab, String actionId) {
        Action action = ShortcutsExtension.actionsOf(tab).get(actionId);
        if (action == null) {
            return false;
        }
        if (action.isEnabled()) {
            action.actionPerformed(new ActionEvent(tab.canvas(), ActionEvent.ACTION_PERFORMED, actionId));
        }
        return true;
    }
}
