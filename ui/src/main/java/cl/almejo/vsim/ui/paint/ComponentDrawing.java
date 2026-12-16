package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.Bounds;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.function.Consumer;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

public final class ComponentDrawing {

    private ComponentDrawing() {
    }

    /** Paints {@code component} in document coordinates: moves to its origin and applies its orientation. */
    public static void paint(Graphics2D graphics, ComponentType type, Component component, VisibleState state,
                             ColorScheme scheme, PainterRegistry painters) {
        paintPlaced(graphics, type, component,
                local -> painters.painterFor(type.id()).paint(local, type, component.parameters(), state, scheme));
    }

    /**
     * Runs {@code painting} in {@code component}'s local coordinates (moved to its origin, turned and mirrored as its
     * orientation says: {@link PartTransform#placement}), with antialiasing on: for a painter that needs more than
     * {@link ComponentPainter} gives it (a memory's name, a Terminal's animation).
     */
    public static void paintPlaced(Graphics2D graphics, ComponentType type, Component component,
                                   Consumer<Graphics2D> painting) {
        paintPlaced(graphics, PartTransform.placement(type, component), painting);
    }

    /**
     * Runs {@code painting} with {@code placement} (local pixels to document pixels, from {@link PartTransform})
     * applied and antialiasing on: for a part whose box its painter measures itself (a tunnel's, from its name).
     */
    public static void paintPlaced(Graphics2D graphics, AffineTransform placement, Consumer<Graphics2D> painting) {
        Graphics2D local = (Graphics2D) graphics.create();
        try {
            local.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            local.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            local.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            local.transform(placement);
            painting.accept(local);
        } finally {
            local.dispose();
        }
    }

    public static Rectangle2D documentBounds(ComponentType type, Component component) {
        Bounds bounds = type.bounds(component);
        return new Rectangle2D.Double(bounds.x() * UNIT, bounds.y() * UNIT, bounds.width() * UNIT,
                bounds.height() * UNIT);
    }
}
