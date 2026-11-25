package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.minimap.EdgeArrowsHandle;
import cl.almejo.vsim.ui.minimap.MapColours;
import cl.almejo.vsim.ui.minimap.MinimapHandle;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What a machine's tab puts on its diagram: the edge arrows and the map, the same two widgets the circuit panes have
 * ({@code MinimapExtension}), on the same Ver ▸ Mostrar ▸ «Minimapa» switch. The widgets are edge handles of the
 * {@link MachineCanvas}, installed while the switch is on and taken away when it goes off or the tab goes.
 */
final class MachineMinimap {

    private final MachineCanvas canvas;
    private final AppPreferences preferences;
    private final MinimapHandle map;
    private final EdgeArrowsHandle arrows;
    private final List<Runnable> removers = new ArrayList<>();

    private MachineMinimap(MachineCanvas canvas, AppPreferences preferences) {
        this.canvas = canvas;
        this.preferences = preferences;
        MachineMapHost host = new MachineMapHost(canvas);
        this.map = MinimapHandle.on(canvas, host, preferences, () -> MapColours.of(canvas.colours()));
        this.arrows = new EdgeArrowsHandle(host, preferences::showMinimap, map::area);
    }

    /** Installs the widgets on {@code canvas} while the switch is on; the returned runnable takes everything back. */
    static Runnable install(MachineCanvas canvas, AppPreferences preferences) {
        Objects.requireNonNull(canvas, "canvas");
        Objects.requireNonNull(preferences, "preferences");
        MachineMinimap minimap = new MachineMinimap(canvas, preferences);
        Runnable listener = minimap::follow;
        preferences.addListener(listener);
        minimap.follow();
        return () -> {
            preferences.removeListener(listener);
            minimap.dispose();
        };
    }

    private void follow() {
        canvas.repaint();
        if (preferences.showMinimap() && removers.isEmpty()) {
            removers.add(canvas.addEdgeHandle(arrows));
            removers.add(canvas.addEdgeHandle(map));
            removers.add(map::dispose);
        } else if (!preferences.showMinimap()) {
            dispose();
        }
    }

    private void dispose() {
        removers.forEach(Runnable::run);
        removers.clear();
    }
}
