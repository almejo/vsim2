package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.util.List;
import java.util.Optional;

/**
 * What a canvas shows, reduced to what the map and the arrows need (a circuit's parts and wires, a machine's states
 * and transitions). Nothing here changes with the simulation, so the map does not flicker while the circuit runs.
 */
public interface MapContent {

    /** Grows whenever {@link #items()} or {@link #lines()} change; caches built from them key on it. */
    long revision();

    List<MapItem> items();

    List<MapLine> lines();

    /** The box around every item and line; empty when there is nothing. */
    Optional<Bounds> extent();
}
