package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.Action;

/** The actions of Ventana (and «Cerrar pestaña», also in Archivo) that only hand the work to the window. */
record WindowTabActions(Action closeTab, Action newEmptyTab, Action newView, Action newWindowWithCircuit,
                        Action moveGroup, Action foldGroup, Action nextTab, Action previousTab,
                        Action closeComponents, Action reopenClosedTab) {

    static WindowTabActions create(WindowCommands window) {
        Action closeTab = NamedActions.withKey("action.closeTab", "window.closeTab", window::closeTab);
        Action newEmptyTab = NamedActions.withKey("action.newEmptyTab", "window.newEmptyTab", window::newEmptyTab);
        Action newView = Actions.of(Messages.text("action.newWindow"), window::newView);
        Action newWindowWithCircuit = NamedActions.withKey("action.newWindowWithCircuit", "window.newWindow",
                window::newWindowWithCircuit);
        Action moveGroup = Actions.of(Messages.text("action.moveGroup"), window::moveGroupToNewWindow);
        Actions.disabledBecause(moveGroup, () -> Messages.text("reason.oneGroup"));
        Action foldGroup = Actions.of(Messages.text("action.foldGroup"), window::toggleFold);
        Action nextTab = NamedActions.withKey("action.nextTab", "window.nextTab", window::nextTab);
        Action previousTab = NamedActions.withKey("action.previousTab", "window.previousTab", window::previousTab);
        Action closeComponents = Actions.of(Messages.text("action.closeComponents"), window::closeComponents);
        Action reopenClosedTab = NamedActions.withKey("action.reopenClosedTab", "window.reopenClosedTab",
                window::reopenClosedTab);
        Actions.disabledBecause(reopenClosedTab, () -> Messages.text("reason.noClosedTabs"));
        reopenClosedTab.setEnabled(window.hasClosedTabs());
        return new WindowTabActions(closeTab, newEmptyTab, newView, newWindowWithCircuit, moveGroup, foldGroup,
                nextTab, previousTab, closeComponents, reopenClosedTab);
    }
}
