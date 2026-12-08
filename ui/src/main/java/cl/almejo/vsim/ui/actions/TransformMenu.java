package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.JMenu;

/**
 * «Rotar y espejar ▸»: the one submenu Editar and both context menus (a part, a multi-selection) hold in place of
 * loose «Rotar» items, so the three always offer the same four: Rotar ↻, Rotar ↺, then Espejar ↔ and Espejar ↕. Its
 * items are disabled, never hidden, when they do not apply.
 */
public final class TransformMenu {

    private TransformMenu() {
    }

    /** A new submenu (a menu belongs to one parent) whose items run {@code actions}' own. */
    public static JMenu create(EditorActions actions) {
        JMenu menu = new JMenu(Messages.text("menu.transform"));
        menu.add(new ShownAcceleratorItem(actions.rotateClockwise()));
        menu.add(new ShownAcceleratorItem(actions.rotateCounterClockwise()));
        menu.addSeparator();
        menu.add(new ShownAcceleratorItem(actions.mirrorHorizontal()));
        menu.add(new ShownAcceleratorItem(actions.mirrorVertical()));
        return ContextMenuEntry.TRANSFORM.tag(menu);
    }
}
