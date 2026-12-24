package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.Icon;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * Palette icon drawn by the same painter as the canvas, so both always match: the type with its default parameters,
 * or with a preset's ({@code negate} for the NAND's bubble). A part too big for that has the drawing its painter
 * offers ({@link ComponentPainter#iconDrawing()}). It grows with the interface size, read at every paint.
 */
public final class ComponentIcon implements Icon {

    private static final double PADDING = 3;

    private final ComponentType type;
    private final ComponentPainter painter;
    private final ColorScheme scheme;
    private final int size;
    private final Map<String, Object> parameters;

    /** An icon {@code size} pixels wide before UI scaling. */
    public ComponentIcon(ComponentType type, ComponentPainter painter, ColorScheme scheme, int size) {
        this(type, painter, scheme, size, Map.of());
    }

    /** {@code parameters} are drawn on top of the type's defaults. */
    public ComponentIcon(ComponentType type, ComponentPainter painter, ColorScheme scheme, int size,
                         Map<String, Object> parameters) {
        this.type = type;
        this.painter = painter;
        this.scheme = scheme;
        this.size = size;
        this.parameters = Map.copyOf(parameters);
    }

    public ColorScheme scheme() {
        return scheme;
    }

    @Override
    public void paintIcon(java.awt.Component owner, Graphics graphics, int x, int y) {
        Graphics2D local = (Graphics2D) graphics.create();
        try {
            local.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int side = getIconWidth();
            local.clipRect(x, y, side, side);
            local.translate(x, y);
            Optional<IconDrawing> drawing = painter.iconDrawing();
            if (drawing.isPresent()) {
                paintDrawing(local, drawing.get(), side);
            } else {
                paintPart(local, side);
            }
        } finally {
            local.dispose();
        }
    }

    private void paintDrawing(Graphics2D graphics, IconDrawing drawing, int side) {
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        graphics.scale(side / IconDrawing.SIZE, side / IconDrawing.SIZE);
        drawing.paint(graphics, scheme);
    }

    /** The whole part as the canvas draws it, shrunk to fit the square. */
    private void paintPart(Graphics2D graphics, int side) {
        double contentWidth = type.size().width() * UNIT + 2 * PADDING;
        double contentHeight = type.size().height() * UNIT + 2 * PADDING;
        double scale = Math.min(side / contentWidth, side / contentHeight);
        graphics.translate((side - contentWidth * scale) / 2, (side - contentHeight * scale) / 2);
        graphics.scale(scale, scale);
        graphics.translate(PADDING, PADDING);
        painter.paint(graphics, type, type.resolveParameters(parameters), VisibleState.NONE, scheme);
    }

    @Override
    public int getIconWidth() {
        return UIScale.scale(size);
    }

    @Override
    public int getIconHeight() {
        return UIScale.scale(size);
    }
}
