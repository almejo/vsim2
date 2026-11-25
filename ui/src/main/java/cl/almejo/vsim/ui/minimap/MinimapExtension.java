package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.actions.Actions;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.window.EditorExtension;
import cl.almejo.vsim.ui.window.EditorView;
import cl.almejo.vsim.ui.window.MenuSlot;
import cl.almejo.vsim.ui.window.MenuSlots;

import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import java.awt.Rectangle;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Ver ▸ Mostrar ▸ «Minimapa»: a check box (shortcut id {@code view.minimap}, no default key, on by default) that mirrors
 * {@link AppPreferences#showMinimap()}, the one switch for the edge arrows and the map. On every pane of the window
 * (split views included, through {@link EditorView#forEachPane}) a {@link PaneMinimap} puts its handles while the
 * switch is on; turning it off, closing a pane or uninstalling takes them all back.
 */
public final class MinimapExtension implements EditorExtension {

    static final String SHORTCUT = "view.minimap";

    private final Function<CircuitCanvas, Optional<Rectangle>> presentPanel;

    /** The map and arrows with no «Presentar» panel to keep clear of. */
    public MinimapExtension() {
        this(pane -> Optional.empty());
    }

    /**
     * @param presentPanel where the AI's «Presentar» panel covers a pane, in its pixels; empty while it is hidden
     */
    public MinimapExtension(Function<CircuitCanvas, Optional<Rectangle>> presentPanel) {
        this.presentPanel = Objects.requireNonNull(presentPanel, "presentPanel");
    }

    @Override
    public Runnable install(EditorView view) {
        AppPreferences preferences = view.services().preferences();
        Action toggle = Actions.of(Messages.text("action.minimap"),
                () -> preferences.setShowMinimap(!preferences.showMinimap()));
        toggle.putValue(Action.SHORT_DESCRIPTION, Messages.text("action.minimap"));
        toggle.putValue(Action.SELECTED_KEY, preferences.showMinimap());
        JCheckBoxMenuItem menuItem = new JCheckBoxMenuItem(toggle);
        menuItem.putClientProperty(Actions.SEARCH_TERMS, Messages.text("minimap.searchTerms"));
        Runnable menuRemover = MenuSlots.add(view, MenuSlot.MINIMAP, menuItem);
        Runnable shortcutRemover = view.registerShortcutAction(SHORTCUT, toggle);
        Map<CircuitCanvas, PaneMinimap> panes = new LinkedHashMap<>();
        Runnable preferencesListener = () -> {
            toggle.putValue(Action.SELECTED_KEY, preferences.showMinimap());
            panes.values().forEach(pane -> pane.show(preferences.showMinimap()));
        };
        preferences.addListener(preferencesListener);
        Runnable panesRemover = view.forEachPane(pane -> installOn(pane, preferences, panes));
        return () -> uninstall(preferences, preferencesListener, panesRemover, shortcutRemover, menuRemover);
    }

    private static void uninstall(AppPreferences preferences, Runnable preferencesListener, Runnable panesRemover,
                                  Runnable shortcutRemover, Runnable menuRemover) {
        panesRemover.run();
        preferences.removeListener(preferencesListener);
        shortcutRemover.run();
        menuRemover.run();
    }

    private Runnable installOn(CircuitCanvas pane, AppPreferences preferences, Map<CircuitCanvas, PaneMinimap> panes) {
        PaneMinimap minimap = new PaneMinimap(pane, preferences, presentPanel);
        panes.put(pane, minimap);
        minimap.show(preferences.showMinimap());
        return () -> {
            minimap.dispose();
            panes.remove(pane);
        };
    }
}
