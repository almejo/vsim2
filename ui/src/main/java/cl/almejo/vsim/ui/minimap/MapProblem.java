package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.util.Objects;

/** A problem the map marks with a red dot and the arrows turn red toward: where it is, in grid units, and its text. */
public record MapProblem(Bounds bounds, String text) {

    public MapProblem {
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(text, "text");
    }
}
