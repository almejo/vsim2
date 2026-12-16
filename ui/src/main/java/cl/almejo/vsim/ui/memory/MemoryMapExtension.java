package cl.almejo.vsim.ui.memory;

import cl.almejo.vsim.ui.app.Animations;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.InspectorPanel;
import cl.almejo.vsim.ui.window.panes.EveryPane;

import java.util.Objects;
import java.util.function.Function;

/**
 * Adds the «Mapa de memoria» tab (spec §6) to every editor view: it follows the view's selection, the document's
 * changes and the active pane's snapshots; disposing the view removes every listener and stops the frames.
 */
public final class MemoryMapExtension implements EditorExtension {

    private final Function<EditorView, MemoryMapActions> actions;

    /** {@code actions} gives each view what a click on a cell and «Volcar…» do. */
    public MemoryMapExtension(Function<EditorView, MemoryMapActions> actions) {
        this.actions = Objects.requireNonNull(actions, "actions");
    }

    @Override
    public Runnable install(EditorView view) {
        MemoryMapPanel panel = new MemoryMapPanel(view.openDocument(), actions.apply(view),
                () -> view.services().appearance().scheme());
        panel.setAnimations(() -> Animations.enabled(view.services().preferences()));
        view.inspector()
                .addTab(InspectorPanel.MEMORY_MAP, Messages.text("memory.map.tab"), InspectorPanel.MEMORY_MAP_ICON,
                panel);
        view.inspector().showShortcut(InspectorPanel.MEMORY_MAP, view.inspectorToggleAction(InspectorPanel.MEMORY_MAP));
        Runnable selectionListener = () -> panel.follow(view.selection().ids());
        view.selection().addListener(selectionListener);
        Runnable documentListener = panel::documentChanged;
        view.openDocument().addChangeListener(documentListener);
        Runnable stopSnapshots = EveryPane.addActivePaneSnapshotListener(view, snapshot -> panel.refresh());
        return () -> uninstall(view, panel, stopSnapshots, documentListener, selectionListener);
    }

    private static void uninstall(EditorView view, MemoryMapPanel panel, Runnable stopSnapshots,
                                  Runnable documentListener, Runnable selectionListener) {
        stopSnapshots.run();
        view.openDocument().removeChangeListener(documentListener);
        view.selection().removeListener(selectionListener);
        panel.dispose();
    }
}
