package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * What {@link MinimapExtension} puts on one pane: today the edge arrows; the map handle joins them in {@link #show}.
 * {@link #show(boolean)} follows the Ver ▸ Mostrar ▸ «Minimapa» switch; {@link #dispose()} takes everything back when
 * the pane goes away or the extension is uninstalled.
 */
final class PaneMinimap {

    private final CircuitCanvas pane;
    private final CanvasMapHost host;
    private final EdgeArrowsHandle arrows;
    private final List<Runnable> removers = new ArrayList<>();

    PaneMinimap(CircuitCanvas pane, AppPreferences preferences,
                Function<CircuitCanvas, Optional<Rectangle>> presentPanel) {
        this.pane = pane;
        this.host = new CanvasMapHost(pane, presentPanel);
        this.arrows = new EdgeArrowsHandle(host, preferences::showMinimap, this::mapArea);
    }

    /** The pane's map host, for the widgets that join the arrows. */
    CanvasMapHost host() {
        return host;
    }

    /**
     * Where the map (or its collapsed button) is in this pane, empty when none is drawn: the arrows slide past it.
     * Nothing draws a map yet, so nothing is avoided; the map handle makes this answer its own rectangle.
     */
    private Rectangle mapArea() {
        return new Rectangle();
    }

    /** Puts the handles on the pane, or takes them away; calling it with the state it is in does nothing. */
    void show(boolean shown) {
        if (shown && removers.isEmpty()) {
            removers.add(pane.addEdgeHandle(arrows));
        } else if (!shown) {
            dispose();
        }
    }

    void dispose() {
        removers.forEach(Runnable::run);
        removers.clear();
    }
}
