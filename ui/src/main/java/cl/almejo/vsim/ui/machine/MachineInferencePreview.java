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
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The inferred machine's diagram in the «¿Qué máquina es?» dialog: the machine's own painter, fitted to the room (never
 * bigger than 100 %, {@link MachineDiagramFit}), read-only; the states no arrow leads to from the initial one are drawn dashed. Colours are the
 * scheme's, asked each time it paints.
 */
final class MachineInferencePreview extends JComponent {

    private static final long serialVersionUID = 1L;
    private static final int PREFERRED_WIDTH = 520;
    private static final int PREFERRED_HEIGHT = 380;
    /** The room left around the diagram, in pixels at 100 %. */
    private static final double MARGIN = 16;
    private static final float DASHED_WIDTH = 2.6f;
    private static final float ERASER_WIDTH = 4.5f;
    private static final float[] DASHES = {7f, 5f};
    /** Java's default limit for mitred corners; a circle has none, but the dashed stroke's constructor needs one. */
    private static final float MITER_LIMIT = 10f;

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
        MachineDiagramFit.paint(graphics, getWidth(), getHeight(), MARGIN, machine, geometry, colours,
                canvas -> paintDashes(canvas, colours));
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
            canvas.setStroke(new BasicStroke(DASHED_WIDTH, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MITER_LIMIT, DASHES,
                    0f));
            canvas.draw(geometry.circle(stateId));
        }
    }
}
