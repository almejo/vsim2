package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import java.awt.Dimension;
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

    /** The states drawn dashed: the unreachable ones, when they are shown. */
    @Override
    Set<String> dashedStateIds() {
        // the superclass constructor draws the machine before this field is set: nothing is dashed yet
        return unreachable == null ? Set.of() : unreachable;
    }
}
