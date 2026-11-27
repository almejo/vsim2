package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * A machine's diagram, small and fitted to the component, for the before / after of the Moore ⇄ Mealy preview. It only
 * shows: no selection, no glows, no gestures. The colours are read from the scheme at each paint.
 */
final class MachineMiniature extends JComponent {

    private static final long serialVersionUID = 1L;
    private static final int PREFERRED_WIDTH = 300;
    private static final int PREFERRED_HEIGHT = 190;
    /** Room around the drawing, in pixels. */
    private static final double MARGIN = 10;
    /** A miniature never magnifies a small diagram past its real size. */
    private static final double MAXIMUM_SCALE = 1;

    private final transient StateMachine machine;
    private final transient Supplier<ColorScheme> scheme;

    MachineMiniature(StateMachine machine, Supplier<ColorScheme> scheme) {
        this.machine = Objects.requireNonNull(machine, "machine");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        setPreferredSize(new Dimension(PREFERRED_WIDTH, PREFERRED_HEIGHT));
    }

    /** The machine this miniature draws. */
    StateMachine machine() {
        return machine;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            ColorScheme colours = scheme.get();
            canvas.setColor(MachineColors.background(colours));
            canvas.fillRect(0, 0, getWidth(), getHeight());
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            MachineDiagramGeometry geometry = MachineDiagramGeometry.of(machine);
            Optional<Rectangle2D> bounds = geometry.bounds();
            if (bounds.isEmpty()) {
                return;
            }
            canvas.transform(fit(bounds.get()));
            MachineDiagramPainter.paint(canvas, machine, geometry,
                    new MachineDiagramPainter.Marks(Optional.empty(), new MachineSelection()), colours);
        } finally {
            canvas.dispose();
        }
    }

    /** The transform that puts {@code bounds} in the middle of the component, as large as fits. */
    private AffineTransform fit(Rectangle2D bounds) {
        double scale = Math.min(MAXIMUM_SCALE, Math.min((getWidth() - 2 * MARGIN) / Math.max(bounds.getWidth(), 1),
                (getHeight() - 2 * MARGIN) / Math.max(bounds.getHeight(), 1)));
        AffineTransform transform = new AffineTransform();
        transform.translate(getWidth() / 2.0, getHeight() / 2.0);
        transform.scale(scale, scale);
        transform.translate(-bounds.getCenterX(), -bounds.getCenterY());
        return transform;
    }
}
