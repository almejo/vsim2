package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.PreferenceCheckItem;

import java.awt.Rectangle;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Ver ▸ Mostrar ▸ «Minimapa»: a check box (shortcut id {@code view.minimap}, no default key, on by default) that mirrors
 * {@link AppPreferences#showMinimap()}, the one switch for the edge arrows and the map. On every pane of the window
 * (split views included, through {@link EditorView#forEachPane}) a {@link CanvasMinimap} puts its handles while the
 * switch is on; turning it off, closing a pane or uninstalling takes them all back.
 */
public final class MinimapExtension implements EditorExtension {

    static final String SHORTCUT = "view.minimap";

    private static final PreferenceCheckItem SWITCH = new PreferenceCheckItem("action.minimap", "minimap.searchTerms",
            MenuSlot.MINIMAP, SHORTCUT, AppPreferences::showMinimap, AppPreferences::setShowMinimap);

    private final Function<CircuitCanvas, Optional<Rectangle>> presentPanel;

    /**
     * @param presentPanel where the AI's «Presentar» panel covers a pane, in its pixels; empty while it is hidden
     */
    public MinimapExtension(Function<CircuitCanvas, Optional<Rectangle>> presentPanel) {
        this.presentPanel = Objects.requireNonNull(presentPanel, "presentPanel");
    }

    @Override
    public Runnable install(EditorView view) {
        AppPreferences preferences = view.services().preferences();
        Teardown teardown = new Teardown();
        teardown.add(SWITCH.install(view));
        teardown.add(view.forEachPane(pane -> installOn(pane, preferences)));
        return teardown::run;
    }

    private Runnable installOn(CircuitCanvas pane, AppPreferences preferences) {
        return CanvasMinimap.install(pane, pane::addEdgeHandle, new CanvasMapHost(pane, presentPanel), preferences,
                () -> MapColours.of(pane.scheme()));
    }
}
