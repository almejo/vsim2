package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The inferred machine's diagram in the «¿Qué máquina es?» dialog: the machine's own painter, fitted to the room (never
 * bigger than 100 %), read-only; the states no arrow leads to from the initial one are drawn dashed. Colours are the
 * scheme's, asked each time it paints.
 */
final class MachineInferencePreview extends JComponent {

    private static final long serialVersionUID = 1L;
        private static final int PREFERRED_WIDTH = 520;
    private static final int PREFERRED_HEIGHT = 380;
    /** The room left around the diagram, in pixels. */
    private static final double MARGIN = 16;
    private static final float DASHED_WIDTH = 2.6f;
    private static final float ERASER_WIDTH = 4.5f;
    private static final float[] DASHES = {7f, 5f};

    private final transient Supplier<ColorScheme> scheme;
    private transient StateMachine machine;
    private transient MachineDiagramGeometry geometry;
    private transient Set<String> unreachable = Set.of();

    MachineInferencePreview(Supplier<ColorScheme> scheme, StateMachine machine, Set<String> unreachable) {
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        setPreferredSize(new Dimension(UIScale.scale(PREFERRED_WIDTH), UIScale.scale(PREFERRED_HEIGHT)));
        setOpaque(true);
        show(machine, unreachable);
    }

    /** Draws {@code newMachine} from now on, with the states {@code newUnreachable} dashed. */
    void show(StateMachine newMachine, Set<String> newUnreachable) {
        this.machine = Objects.requireNonNull(newMachine, "newMachine");
        this.geometry = MachineDiagramGeometry.of(newMachine);
        this.unreachable = Set.copyOf(newUnreachable);
        repaint();
    }

    /** A drawing with a name a screen reader can say (the panel sets it). */
    @Override
    public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() {
                @Override
                public AccessibleRole getAccessibleRole() {
                    return AccessibleRole.CANVAS;
                }
            };
        }
        return accessibleContext;
    }

    /** The states drawn dashed. */
    Set<String> dashedStateIds() {
        return unreachable;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        ColorScheme colours = scheme.get();
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            canvas.setColor(MachineColors.background(colours));
            canvas.fillRect(0, 0, getWidth(), getHeight());
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Optional<Rectangle2D> bounds = geometry.bounds();
            if (bounds.isPresent()) {
                canvas.transform(fitting(bounds.get()));
                MachineDiagramPainter.paint(canvas, machine, geometry,
                        new MachineDiagramPainter.Marks(Optional.empty(), new MachineSelection()), colours);
                paintDashes(canvas, colours);
            }
        } finally {
            canvas.dispose();
        }
    }

    /** The transform that puts {@code bounds} in the middle of the room at the biggest scale up to 100 %. */
    private AffineTransform fitting(Rectangle2D bounds) {
        double scale = Math.min(1.0, Math.min((getWidth() - 2 * MARGIN) / bounds.getWidth(),
                (getHeight() - 2 * MARGIN) / bounds.getHeight()));
        scale = Math.max(scale, 0.05);
        AffineTransform transform = new AffineTransform();
        transform.translate(getWidth() / 2.0, getHeight() / 2.0);
        transform.scale(scale, scale);
        transform.translate(-bounds.getCenterX(), -bounds.getCenterY());
        return transform;
    }

    /** Over the solid outline the painter drew: the background wipes it, a dashed one in the muted colour follows. */
    private void paintDashes(Graphics2D canvas, ColorScheme colours) {
        for (String stateId : unreachable) {
            if (machine.state(stateId).isEmpty()) {
                continue;
            }
            canvas.setColor(MachineColors.stateFill(colours, machine.state(stateId).orElseThrow(), false));
            canvas.setStroke(new BasicStroke(ERASER_WIDTH));
            canvas.draw(geometry.circle(stateId));
            canvas.setColor(MachineColors.muted(colours));
            canvas.setStroke(new BasicStroke(DASHED_WIDTH, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, DASHES,
                    0f));
            canvas.draw(geometry.circle(stateId));
        }
    }
}
