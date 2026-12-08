package cl.almejo.vsim.ui.window;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * A check item of the View menu that mirrors one boolean preference: clicking it (or its shortcut, or the command
 * palette's «Acciones») flips the preference, and the check follows the preference from any source (another window,
 * the preferences dialog). Installing it puts the item in its slot, registers the shortcut action and listens to the
 * preferences; what {@link #install} returns takes all three back.
 *
 * @param textKey        bundle key of the item's text and tooltip
 * @param searchTermsKey bundle key of the extra words «Acciones» finds the item by
 * @param slot           where in the menu it sits
 * @param shortcutId     its id in the shortcut catalog
 * @param isOn           reads the preference
 * @param setOn          stores the preference
 */
public record PreferenceCheckItem(String textKey, String searchTermsKey, MenuSlot slot, String shortcutId,
                                  Predicate<AppPreferences> isOn, BiConsumer<AppPreferences, Boolean> setOn) {

    public PreferenceCheckItem {
        Objects.requireNonNull(textKey, "textKey");
        Objects.requireNonNull(searchTermsKey, "searchTermsKey");
        Objects.requireNonNull(slot, "slot");
        Objects.requireNonNull(shortcutId, "shortcutId");
        Objects.requireNonNull(isOn, "isOn");
        Objects.requireNonNull(setOn, "setOn");
    }

    /** Adds the item to {@code view}; the returned runnable undoes everything it registered. */
    public Runnable install(EditorView view) {
        AppPreferences preferences = view.services().preferences();
        String text = Messages.text(textKey);
        Action toggle = Actions.of(text, () -> setOn.accept(preferences, !isOn.test(preferences)));
        toggle.putValue(Action.SHORT_DESCRIPTION, text);
        toggle.putValue(Action.SELECTED_KEY, isOn.test(preferences));
        JCheckBoxMenuItem menuItem = new JCheckBoxMenuItem(toggle);
        menuItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text(searchTermsKey));
        Teardown teardown = new Teardown();
        teardown.add(MenuSlots.add(view, slot, menuItem));
        teardown.add(view.registerShortcutAction(shortcutId, toggle));
        Runnable followPreference = () -> toggle.putValue(Action.SELECTED_KEY, isOn.test(preferences));
        preferences.addListener(followPreference);
        teardown.add(() -> preferences.removeListener(followPreference));
        return teardown::run;
    }
}
