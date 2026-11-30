package cl.almejo.vsim.ui.whatsnew;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;

import javax.swing.JMenu;
import javax.swing.JMenuItem;

/** Where the startup features (the tutorial, «Qué hay de nuevo», the tip) put their items in Ayuda. */
final class HelpMenuItems {

    private HelpMenuItems() {
    }

    /**
     * Adds {@code item} to {@code view}'s Ayuda right after the item whose text is the bundle's {@code afterKey}
     * (found by its text), first when that one is not there.
     */
    static void addAfter(EditorView view, JMenuItem item, String afterKey) {
        JMenu help = view.menu(MenuId.HELP);
        String afterText = Messages.text(afterKey);
        int index = 0;
        for (int candidate = 0; candidate < help.getMenuComponentCount(); candidate++) {
            if (help.getMenuComponent(candidate) instanceof JMenuItem existing
                    && afterText.equals(existing.getText())) {
                index = candidate + 1;
                break;
            }
        }
        help.add(item, index);
    }
}
