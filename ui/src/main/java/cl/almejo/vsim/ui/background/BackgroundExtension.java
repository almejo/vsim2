package cl.almejo.vsim.ui.background;

import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;

import java.util.Objects;

/**
 * Tells {@link BackgroundCircuits} which circuits are in view (the ones with a tab in front) and gives every view
 * Simulación ▸ «Seguir simulando en segundo plano».
 */
public final class BackgroundExtension implements EditorExtension {

    private final BackgroundCircuits circuits;

    public BackgroundExtension(BackgroundCircuits circuits) {
        this.circuits = Objects.requireNonNull(circuits, "circuits");
    }

    @Override
    public Runnable install(EditorView view) {
        ViewReason reason = new ViewReason(() -> circuits.addReason(view.openDocument(), Reason.IN_VIEW));
        Teardown teardown = new Teardown();
        teardown.add(KeepRunningItem.install(view, circuits));
        teardown.add(ShownOnScreen.watch(view, reason::setShown));
        return teardown::run;
    }
}
