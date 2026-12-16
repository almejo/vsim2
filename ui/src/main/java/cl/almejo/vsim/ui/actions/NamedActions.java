package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;

import javax.swing.Action;

/** The two ways the editor's own actions are made: with the catalog's default key, or without one. */
final class CatalogActions {

    private CatalogActions() {
    }

    /**
     * The action named by the bundle key {@code nameKey}, with the default key of the catalog entry {@code shortcutId}.
     */
    static Action withKey(String nameKey, String shortcutId, Runnable behavior) {
        return Actions.of(Messages.text(nameKey), ShortcutCatalog.defaultStroke(shortcutId), behavior);
    }

    /** The action named by the bundle key {@code nameKey}, with no key of its own. */
    static Action plain(String nameKey, Runnable behavior) {
        return Actions.of(Messages.text(nameKey), null, behavior);
    }
}
