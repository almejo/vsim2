package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.util.Objects;

/**
 * The parts lying off the view toward one {@link Direction}: how many, the span they cover along the edge (x for the
 * top and bottom, y for the sides; zero for corners), how many problems lie that way, and the bounds of the part
 * nearest to the view's centre (what a click on the arrow travels to). With no parts that way ({@code partCount} 0) the
 * span and the nearest bounds are the problems'. All in grid units.
 */
public record OffViewGroup(Direction direction, int partCount, double spanStart, double spanEnd, int problemCount,
                           Bounds nearest) {

    public OffViewGroup {
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(nearest, "nearest");
    }

    /** Whether at least one problem lies that way: the arrow turns red. */
    public boolean hasProblem() {
        return problemCount > 0;
    }
}
