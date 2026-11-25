package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.minimap.CanvasMinimap;
import cl.almejo.vsim.ui.minimap.MapColours;

import java.util.Objects;

/**
 * What a machine's tab puts on its diagram: the edge arrows and the map, the same two widgets the circuit panes have
 * ({@code MinimapExtension}), on the same Ver ▸ Mostrar ▸ «Minimapa» switch, through the same {@link CanvasMinimap}.
 */
final class MachineMinimap {

    private MachineMinimap() {
    }

    /** Installs the widgets on {@code canvas} while the switch is on; the returned runnable takes everything back. */
    static Runnable install(MachineCanvas canvas, AppPreferences preferences) {
        Objects.requireNonNull(canvas, "canvas");
        return CanvasMinimap.install(canvas, canvas::addEdgeHandle, new MachineMapHost(canvas), preferences,
                () -> MapColours.of(canvas.colours()));
    }
}
