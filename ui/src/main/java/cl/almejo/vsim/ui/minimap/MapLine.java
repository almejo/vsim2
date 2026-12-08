package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.Objects;

/** A straight piece of wire (or a machine's transition) the map draws as a thin line, in grid units. */
public record MapLine(GridPoint start, GridPoint end) {

    public MapLine {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
    }
}
