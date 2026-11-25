package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.i18n.Messages;

import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import java.awt.geom.Point2D;
import java.util.function.Consumer;

/**
 * The map's right-click menu (spec §1): «Mover a ▸» the four corners, «Tamaño ▸» the three sizes as a choice that
 * follows the current one, and «Contraer» as a check item. Each entry hands the new place to {@code apply}; the menu
 * itself keeps nothing, so it is built again for every right click.
 */
final class MapMenu {

    /** Shows the menu over the canvas at a point of it, in its logical pixels; tests keep it instead of showing it. */
    @FunctionalInterface
    interface Opener {
        void open(JPopupMenu menu, Point2D at);
    }

    private MapMenu() {
    }

    /** The menu for a map at {@code current}; a choice calls {@code apply} with the place it leads to. */
    static JPopupMenu of(MapPlacement current, Consumer<MapPlacement> apply) {
        JPopupMenu menu = new JPopupMenu();
        menu.add(moveTo(current, apply));
        menu.add(sizes(current, apply));
        JCheckBoxMenuItem collapse = new JCheckBoxMenuItem(Actions.of(Messages.text("minimap.menu.collapse"),
                () -> apply.accept(current.withCollapsed(!current.collapsed()))));
        collapse.setSelected(current.collapsed());
        menu.add(collapse);
        return menu;
    }

    private static JMenu moveTo(MapPlacement current, Consumer<MapPlacement> apply) {
        JMenu moveTo = new JMenu(Messages.text("minimap.menu.moveTo"));
        for (MapCorner corner : MapCorner.values()) {
            moveTo.add(new JMenuItem(Actions.of(Messages.text(cornerKey(corner)),
                    () -> apply.accept(current.inCorner(corner)))));
        }
        return moveTo;
    }

    private static JMenu sizes(MapPlacement current, Consumer<MapPlacement> apply) {
        JMenu sizes = new JMenu(Messages.text("minimap.menu.size"));
        ButtonGroup group = new ButtonGroup();
        for (MapSize size : MapSize.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(Actions.of(Messages.text(sizeKey(size)),
                    () -> apply.accept(current.withSize(size))));
            item.setSelected(size == current.size());
            group.add(item);
            sizes.add(item);
        }
        return sizes;
    }

    private static String cornerKey(MapCorner corner) {
        return switch (corner) {
            case TOP_LEFT -> "minimap.menu.corner.TOP_LEFT";
            case TOP_RIGHT -> "minimap.menu.corner.TOP_RIGHT";
            case BOTTOM_LEFT -> "minimap.menu.corner.BOTTOM_LEFT";
            case BOTTOM_RIGHT -> "minimap.menu.corner.BOTTOM_RIGHT";
        };
    }

    private static String sizeKey(MapSize size) {
        return switch (size) {
            case SMALL -> "minimap.menu.size.SMALL";
            case MEDIUM -> "minimap.menu.size.MEDIUM";
            case LARGE -> "minimap.menu.size.LARGE";
        };
    }
}
