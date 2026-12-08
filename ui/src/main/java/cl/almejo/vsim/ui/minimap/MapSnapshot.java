package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything the map and the arrows read from one state of a canvas's content, worked out together.
 *
 * @param items  the parts, frames and notes
 * @param lines  the wires or arrows
 * @param extent the box around all of them; empty when there is nothing
 */
public record MapSnapshot(List<MapItem> items, List<MapLine> lines, Optional<Bounds> extent) {

    /** A content with nothing in it. */
    public static final MapSnapshot EMPTY = new MapSnapshot(List.of(), List.of(), Optional.empty());

    public MapSnapshot {
        items = List.copyOf(items);
        lines = List.copyOf(lines);
        Objects.requireNonNull(extent, "extent");
    }
}
