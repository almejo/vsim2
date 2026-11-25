package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * What {@link MinimapExtension} puts on one pane: the edge arrows and the map. {@link #show(boolean)} follows the
 * Ver ▸ Mostrar ▸ «Minimapa» switch; {@link #dispose()} takes everything back when the pane goes away or the extension
 * is uninstalled.
 */
final class PaneMinimap {

    private final CircuitCanvas pane;
    private final CanvasMapHost host;
    private final EdgeArrowsHandle arrows;
    private final MinimapHandle map;
    private final List<Runnable> removers = new ArrayList<>();

    PaneMinimap(CircuitCanvas pane, AppPreferences preferences,
                Function<CircuitCanvas, Optional<Rectangle>> presentPanel) {
        this.pane = pane;
        this.host = new CanvasMapHost(pane, presentPanel);
        this.map = MinimapHandle.on(pane, host, preferences, () -> MapColours.of(pane.scheme()));
        this.arrows = new EdgeArrowsHandle(host, preferences::showMinimap, map::area);
    }

    /**
     * Puts the handles on the pane, or takes them away; calling it with the state it is in does nothing. Repaints
     * either way: the preferences changed, maybe the map's shared place (another pane moved it).
     */
    void show(boolean shown) {
        host.repaint();
        if (shown && removers.isEmpty()) {
            removers.add(pane.addEdgeHandle(arrows));
            removers.add(pane.addEdgeHandle(map));
            removers.add(map::dispose);
        } else if (!shown) {
            dispose();
        }
    }

    void dispose() {
        removers.forEach(Runnable::run);
        removers.clear();
    }
}
