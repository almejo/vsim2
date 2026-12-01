package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A machine's diagram drawn read-only in a small room, fitted to it and never past its real size: the before / after
 * miniatures of Moore ⇄ Mealy ({@link MachineMiniature}) and the preview of «¿Qué máquina es?»
 * ({@link MachineInferencePreview}). No selection, no glows; the colours are the scheme's of this paint.
 */
final class MachineDiagramFit {

    /** The smallest scale: a huge diagram in a tiny room still draws something instead of collapsing to a point. */
    static final double SMALLEST_SCALE = 0.05;
    /** A small diagram is never magnified past its real size. */
    private static final double LARGEST_SCALE = 1;

    private MachineDiagramFit() {
    }

    /**
     * Fills the {@code width} × {@code height} room with the diagram's background and draws {@code machine} fitted in
     * it, {@code margin} pixels at 100 % around it; {@code over} then draws in the diagram's coordinates (the dashed
     * states of the preview). Nothing but the background for a machine without states.
     */
    static void paint(Graphics graphics, int width, int height, double margin, StateMachine machine,
                      MachineDiagramGeometry geometry, ColorScheme colours, Consumer<Graphics2D> over) {
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setColor(MachineColors.background(colours));
            canvas.fillRect(0, 0, width, height);
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Optional<Rectangle2D> bounds = geometry.bounds();
            if (bounds.isEmpty()) {
                return;
            }
            canvas.transform(fitting(bounds.get(), width, height, UIScale.scale((float) margin)));
            MachineDiagramPainter.paint(canvas, machine, geometry,
                    new MachineDiagramPainter.Marks(Optional.empty(), new MachineSelection()), colours);
            over.accept(canvas);
        } finally {
            canvas.dispose();
        }
    }

    /** The transform that puts {@code bounds} in the middle of the room, as large as fits with {@code margin}. */
    static AffineTransform fitting(Rectangle2D bounds, int width, int height, double margin) {
        double scale = Math.min(LARGEST_SCALE, Math.min((width - 2 * margin) / Math.max(bounds.getWidth(), 1),
                (height - 2 * margin) / Math.max(bounds.getHeight(), 1)));
        scale = Math.max(scale, SMALLEST_SCALE);
        AffineTransform transform = new AffineTransform();
        transform.translate(width / 2.0, height / 2.0);
        transform.scale(scale, scale);
        transform.translate(-bounds.getCenterX(), -bounds.getCenterY());
        return transform;
    }
}
