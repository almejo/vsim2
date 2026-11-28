package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.util.Objects;

/**
 * One thing the map draws as a box, in grid units: a part (or a machine's state), a frame with its title, or a note
 * or free text. {@code name} is what hovering the map says (a part's label or type, a frame's title); empty for none.
 */
public record MapItem(Kind kind, Bounds bounds, String name) {

    /** How the map draws the item (spec §2): frames behind with their title, parts as boxes, notes faint. */
    public enum Kind {
        PART, FRAME, NOTE
    }

    public MapItem {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(name, "name");
    }
}
