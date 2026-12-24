package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;

import java.awt.Graphics2D;
import java.util.Map;
import java.util.Optional;

/** Draws one kind of component in local document coordinates (origin = component origin, 8 px per grid unit). */
@FunctionalInterface
public interface ComponentPainter {
    void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
            ColorScheme scheme);

    /**
     * The drawing of this part's icon, for a part too big to be recognised when its whole drawing is shrunk. Empty for
     * the others: their icon is what {@link #paint} draws, so it always matches the canvas.
     */
    default Optional<IconDrawing> iconDrawing() {
        return Optional.empty();
    }
}
