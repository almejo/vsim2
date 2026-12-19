package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.ui.paint.PixelScreenRaster;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The pictures of the pixel screens one view shows. Keeping one here is what keeps it alive: once every view lets go
 * of a picture it is gone.
 */
final class ShownPixelScreens {

    /** Pictures kept at most, a few megabytes each at usual zooms; past it the one painted longest ago goes. */
    private static final int MAXIMUM_SCREENS = 16;

    /** By component, the one painted last at the end. */
    private final Map<ElementId, PixelScreenRaster> rasters = new LinkedHashMap<>();

    /** Keeps {@code raster} for {@code component}, in place of the one it had (a screen made again has another). */
    void keep(ElementId component, PixelScreenRaster raster) {
        rasters.remove(component);
        rasters.put(component, raster);
        if (rasters.size() > MAXIMUM_SCREENS) {
            rasters.remove(rasters.keySet().iterator().next());
        }
    }

    /** Forgets the screens that are no longer in {@code document}. */
    void forgetOutside(CircuitDocument document) {
        if (!rasters.isEmpty()) {
            rasters.keySet().removeIf(id -> document.component(id).isEmpty());
        }
    }

    void forgetAll() {
        rasters.clear();
    }

    int size() {
        return rasters.size();
    }
}
