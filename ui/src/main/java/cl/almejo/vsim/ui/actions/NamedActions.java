package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;

import javax.swing.Action;

/** Actions made from a bundle key (the name) and a catalog id (the default key), so no file spells that twice. */
final class NamedActions {

    private NamedActions() {
    }

    /**
     * The action named by the bundle key {@code nameKey}, with the default key of the catalog entry {@code shortcutId}.
     */
    static Action withKey(String nameKey, String shortcutId, Runnable behavior) {
        return Actions.of(Messages.text(nameKey), ShortcutCatalog.defaultStroke(shortcutId), behavior);
    }
}
