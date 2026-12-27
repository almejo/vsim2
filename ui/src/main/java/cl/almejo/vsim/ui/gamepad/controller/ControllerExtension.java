package cl.almejo.vsim.ui.gamepad.controller;

import cl.almejo.vsim.ui.app.ActiveWindow;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import java.util.Objects;

/** Lets the computer's game controllers play in every editor view, in the one the user looks at. */
public final class ControllerExtension implements EditorExtension {

    private final Controllers controllers;

    /** {@code controllers} are shared by every view of the application. */
    public ControllerExtension(Controllers controllers) {
        this.controllers = Objects.requireNonNull(controllers, "controllers");
    }

    @Override
    public Runnable install(EditorView view) {
        return ControllerPlay.install(view, controllers, () -> ActiveWindow.shows(view),
                whenDeactivated -> ActiveWindow.onDeactivated(view, whenDeactivated));
    }
}
