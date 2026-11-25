package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.Teardown;
import cl.almejo.vsim.ui.canvas.edges.EdgeHandle;

import javax.swing.JComponent;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What the minimap puts on one canvas (a circuit pane, a state machine's diagram): the edge arrows and the map, as
 * edge handles of that canvas, there while the Ver ▸ Mostrar ▸ «Minimapa» switch is on and taken away when it goes off
 * or the canvas goes. The one place that installs and removes them, so both kinds of canvas follow the same rule.
 * EDT only.
 */
public final class CanvasMinimap {

    private final Function<EdgeHandle, Runnable> addEdgeHandle;
    private final MapHost host;
    private final MinimapHandle map;
    private final EdgeArrowsHandle arrows;
    private final Teardown handles = new Teardown();
    private boolean shown;

    private CanvasMinimap(JComponent canvas, Function<EdgeHandle, Runnable> addEdgeHandle, MapHost host,
                          AppPreferences preferences, Supplier<MapColours> colours) {
        this.addEdgeHandle = addEdgeHandle;
        this.host = host;
        this.map = MinimapHandle.on(canvas, host, preferences, colours);
        this.arrows = new EdgeArrowsHandle(host, preferences::showMinimap, map::area);
    }

    /**
     * Puts the arrows and the map on {@code canvas} while the switch is on, following it from now on; the returned
     * runnable takes everything back (the canvas or the extension goes away).
     *
     * @param canvas        where the map's right-click menu shows
     * @param addEdgeHandle adds an edge handle to {@code canvas} and returns its removal
     * @param host          {@code canvas} as the map and the arrows see it
     * @param preferences   the switch, the map's shared place and whether animations are on
     * @param colours       the map's colours, read at each paint from the canvas's scheme
     */
    public static Runnable install(JComponent canvas, Function<EdgeHandle, Runnable> addEdgeHandle, MapHost host,
                                   AppPreferences preferences, Supplier<MapColours> colours) {
        CanvasMinimap minimap = new CanvasMinimap(Objects.requireNonNull(canvas, "canvas"),
                Objects.requireNonNull(addEdgeHandle, "addEdgeHandle"), Objects.requireNonNull(host, "host"),
                Objects.requireNonNull(preferences, "preferences"), Objects.requireNonNull(colours, "colours"));
        Runnable follower = () -> minimap.show(preferences.showMinimap());
        follower.run();
        preferences.addListener(follower);
        Teardown teardown = new Teardown();
        teardown.add(() -> minimap.show(false));
        teardown.add(() -> preferences.removeListener(follower));
        return teardown::run;
    }

    /**
     * Puts the handles on the canvas, or takes them away; calling it with the state it is in does nothing. Repaints
     * either way: the preferences changed, maybe the map's shared place (another pane moved it).
     */
    private void show(boolean wanted) {
        host.repaint();
        if (wanted && !shown) {
            handles.add(addEdgeHandle.apply(arrows));
            handles.add(addEdgeHandle.apply(map));
            handles.add(map::dispose);
            shown = true;
        } else if (!wanted && shown) {
            shown = false;
            handles.run();
        }
    }
}
