package cl.almejo.vsim.ui.background;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuId;

import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JPopupMenu;

/**
 * Simulación ▸ «Seguir simulando en segundo plano», the last of the menu: the circuit goes on with no tab in view,
 * until it closes. Checked and disabled while the preference «Simular todos los circuitos abiertos» already does it.
 */
final class KeepRunningItem {

    private final BackgroundCircuits circuits;
    private final OpenDocument document;
    private final Action action;

    private KeepRunningItem(BackgroundCircuits circuits, OpenDocument document) {
        this.circuits = circuits;
        this.document = document;
        this.action = Actions.of(Messages.text("action.keepRunning"),
                () -> circuits.keep(document, !circuits.isKept(document)));
        action.putValue(Action.SHORT_DESCRIPTION, Messages.text("action.keepRunning.tooltip"));
        Actions.disabledBecause(action, () -> Messages.text("action.keepRunning.every"));
    }

    /** Adds the item to {@code view}; the returned runnable undoes everything it registered. */
    static Runnable install(EditorView view, BackgroundCircuits circuits) {
        KeepRunningItem item = new KeepRunningItem(circuits, view.openDocument());
        item.refresh();
        JCheckBoxMenuItem menuItem = new JCheckBoxMenuItem(item.action);
        menuItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("action.keepRunning.searchTerms"));
        JMenu menu = view.menu(MenuId.SIMULATION);
        JPopupMenu.Separator separator = new JPopupMenu.Separator();
        menu.add(separator);
        menu.add(menuItem);
        Teardown teardown = new Teardown();
        teardown.add(() -> {
            menu.remove(menuItem);
            menu.remove(separator);
        });
        teardown.add(view.registerShortcutAction("simulation.keepRunning", item.action));
        teardown.add(circuits.addListener(item::refresh));
        return teardown::run;
    }

    private void refresh() {
        boolean everyCircuit = circuits.everyCircuitRuns();
        action.setEnabled(!everyCircuit);
        action.putValue(Action.SELECTED_KEY, everyCircuit || circuits.isKept(document));
    }
}
