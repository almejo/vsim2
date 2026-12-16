package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.Action;

/** The actions of Ventana (and «Cerrar pestaña», also in Archivo) that only hand the work to the window. */
record WindowTabActions(Action closeTab, Action newEmptyTab, Action newView, Action newWindowWithCircuit,
                        Action moveGroup, Action foldGroup, Action nextTab, Action previousTab,
                        Action closeComponents, Action reopenClosedTab) {

    static WindowTabActions create(WindowCommands window) {
        Action closeTab = Actions.of(Messages.text("action.closeTab"), ShortcutCatalog.defaultStroke("window.closeTab"),
                window::closeTab);
        Action newEmptyTab = Actions.of(Messages.text("action.newEmptyTab"),
                ShortcutCatalog.defaultStroke("window.newEmptyTab"), window::newEmptyTab);
        Action newView = Actions.of(Messages.text("action.newWindow"), null, window::newView);
        Action newWindowWithCircuit = Actions.of(Messages.text("action.newWindowWithCircuit"),
                ShortcutCatalog.defaultStroke("window.newWindow"), window::newWindowWithCircuit);
        Action moveGroup = Actions.of(Messages.text("action.moveGroup"), null, window::moveGroupToNewWindow);
        Actions.disabledBecause(moveGroup, () -> Messages.text("reason.oneGroup"));
        Action foldGroup = Actions.of(Messages.text("action.foldGroup"), null, window::toggleFold);
        // Ctrl on every platform: ⌘+Tab is the system's application switcher on macOS
        Action nextTab = Actions.of(Messages.text("action.nextTab"), ShortcutCatalog.defaultStroke("window.nextTab"),
                window::nextTab);
        Action previousTab = Actions.of(Messages.text("action.previousTab"),
                ShortcutCatalog.defaultStroke("window.previousTab"), window::previousTab);
        Action closeComponents = Actions.of(Messages.text("action.closeComponents"), null, window::closeComponents);
        Action reopenClosedTab = Actions.of(Messages.text("action.reopenClosedTab"),
                ShortcutCatalog.defaultStroke("window.reopenClosedTab"), window::reopenClosedTab);
        Actions.disabledBecause(reopenClosedTab, () -> Messages.text("reason.noClosedTabs"));
        reopenClosedTab.setEnabled(window.hasClosedTabs());
        return new WindowTabActions(closeTab, newEmptyTab, newView, newWindowWithCircuit, moveGroup, foldGroup,
                nextTab, previousTab, closeComponents, reopenClosedTab);
    }
}
