package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The inferred machine's diagram in the «¿Qué máquina es?» dialog: the machine tab's own drawing, read-only and with
 * its zoom ({@link MachineDiagramViewer}); the states no arrow leads to from the initial one are drawn dashed.
 */
final class MachineInferencePreview extends MachineDiagramViewer {

    private static final long serialVersionUID = 1L;
    private static final int PREFERRED_WIDTH = 520;
    private static final int PREFERRED_HEIGHT = 380;
    private static final float DASHED_WIDTH = 2.6f;
    private static final float ERASER_WIDTH = 4.5f;
    private static final float[] DASHES = {7f, 5f};
    /** Java's default limit for mitred corners; a circle has none, but the dashed stroke's constructor needs one. */
    private static final float MITER_LIMIT = 10f;

    private transient Set<String> unreachable = Set.of();

    MachineInferencePreview(Supplier<ColorScheme> scheme, StateMachine machine, Set<String> unreachable) {
        super(scheme, machine);
        setPreferredSize(new Dimension(UIScale.scale(PREFERRED_WIDTH), UIScale.scale(PREFERRED_HEIGHT)));
        this.unreachable = Set.copyOf(unreachable);
    }

    /** Draws {@code newMachine} from now on, with the states {@code newUnreachable} dashed. */
    void show(StateMachine newMachine, Set<String> newUnreachable) {
        this.unreachable = Set.copyOf(newUnreachable);
        show(newMachine);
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

    /** Over the solid outline the painter drew: the background wipes it, a dashed one in the muted colour follows. */
    @Override
    protected void paintOver(Graphics2D canvas, ColorScheme colours) {
        for (String stateId : unreachable) {
            if (machine().state(stateId).isEmpty()) {
                continue;
            }
            canvas.setColor(MachineColors.stateFill(colours, machine().state(stateId).orElseThrow(), false));
            canvas.setStroke(new BasicStroke(ERASER_WIDTH));
            canvas.draw(geometry().circle(stateId));
            canvas.setColor(MachineColors.muted(colours));
            canvas.setStroke(new BasicStroke(DASHED_WIDTH, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, MITER_LIMIT, DASHES,
                    0f));
            canvas.draw(geometry().circle(stateId));
        }
    }
}
