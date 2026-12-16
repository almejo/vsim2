package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.shortcuts.ShortcutCatalog;
import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.Action;

/** The actions of Archivo that only hand the work to the window (new, open, save, save as, close window, exit). */
record FileActions(Action newDocument, Action open, Action save, Action saveAs, Action closeWindow, Action exit) {

    static FileActions create(WindowCommands window) {
        return new FileActions(
                Actions.of(Messages.text("action.new"), ShortcutCatalog.defaultStroke("file.new"),
                        window::newDocument),
                Actions.of(Messages.text("action.open"), ShortcutCatalog.defaultStroke("file.open"), window::open),
                Actions.of(Messages.text("action.save"), ShortcutCatalog.defaultStroke("file.save"), window::save),
                Actions.of(Messages.text("action.saveAs"), ShortcutCatalog.defaultStroke("file.saveAs"),
                        window::saveAs),
                Actions.of(Messages.text("action.closeWindow"), ShortcutCatalog.defaultStroke("window.closeWindow"),
                        window::closeWindow),
                Actions.of(Messages.text("action.exit"), ShortcutCatalog.defaultStroke("file.exit"), window::exit));
    }
}
