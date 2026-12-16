package cl.almejo.vsim.ui.actions;

import cl.almejo.vsim.ui.window.WindowCommands;

import javax.swing.Action;

/** The actions of Archivo that only hand the work to the window (new, open, save, save as, close window, exit). */
record FileActions(Action newDocument, Action open, Action save, Action saveAs, Action closeWindow, Action exit) {

    static FileActions create(WindowCommands window) {
        return new FileActions(
                NamedActions.withKey("action.new", "file.new", window::newDocument),
                NamedActions.withKey("action.open", "file.open", window::open),
                NamedActions.withKey("action.save", "file.save", window::save),
                NamedActions.withKey("action.saveAs", "file.saveAs", window::saveAs),
                NamedActions.withKey("action.closeWindow", "window.closeWindow", window::closeWindow),
                NamedActions.withKey("action.exit", "file.exit", window::exit));
    }
}
