package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;

import javax.swing.Action;
import javax.swing.JMenuItem;

/**
 * The menu item of a machine feature in Lógica («Probar…», «Convertir a circuito…», «¿Qué máquina es?»): the item of
 * its action in its slot, with the other words people search it by in «Acciones» (Ctrl+K), and its shortcut id; the
 * {@link Teardown} takes both back.
 */
final class MachineLogicItem {

    private MachineLogicItem() {
    }

    static void put(EditorView view, Teardown teardown, Action action, String shortcutId, MenuSlot slot,
                    String searchTermsKey) {
        JMenuItem item = new JMenuItem(action);
        item.putClientProperty(Actions.SEARCH_TERMS, Messages.text(searchTermsKey));
        teardown.add(view.registerShortcutAction(shortcutId, action));
        teardown.add(MenuSlots.add(view, slot, item));
    }
}
