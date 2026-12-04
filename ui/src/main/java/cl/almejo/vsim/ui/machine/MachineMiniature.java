package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.util.function.Supplier;

/**
 * A machine's diagram for the before / after of the Moore ⇄ Mealy preview: the machine tab's own drawing, read-only,
 * that zooms and pans ({@link MachineDiagramViewer}). It asks for the room that shows its whole diagram at
 * {@link #OPENING_ZOOM}, between {@link #MINIMUM_WIDTH} x {@link #MINIMUM_HEIGHT} and {@link #MAXIMUM_WIDTH} x
 * {@link #MAXIMUM_HEIGHT}, so a classroom machine opens whole and readable; its size follows the interface size. The
 * gestures hint goes under it, in the dialog, not as a tooltip over the dialog's text.
 */
final class MachineMiniature extends MachineDiagramViewer {

    private static final long serialVersionUID = 1L;
    static final int MINIMUM_WIDTH = 300;
    static final int MINIMUM_HEIGHT = 220;
    /** Wide enough for the widest bundled machine (a row of five states) whole at {@link #READABLE_FLOOR}. */
    static final int MAXIMUM_WIDTH = 810;
    /** The widest a miniature may be for the before and after to stand side by side; wider ones stack. */
    static final int SIDE_BY_SIDE_WIDTH = 520;
    static final int MAXIMUM_HEIGHT = 420;
    /** The zoom the preferred size shows the whole diagram at: above {@link #READABLE_FLOOR}, a little under 1. */
    private static final double OPENING_ZOOM = 0.8;

    MachineMiniature(StateMachine machine, Supplier<ColorScheme> scheme) {
        super(scheme, machine);
        hintOutside();
        opensWhole();
        Rectangle2D bounds = MachineElementBounds.ofDiagram(machine).orElseGet(Rectangle2D.Double::new);
        setPreferredSize(new Dimension(UIScale.scale(room(bounds.getWidth(), MINIMUM_WIDTH, MAXIMUM_WIDTH)),
                UIScale.scale(room(bounds.getHeight(), MINIMUM_HEIGHT, MAXIMUM_HEIGHT))));
    }

    /** The size both miniatures of a pair share, so the before and the after are drawn in the same room. */
    static Dimension sharedSize(MachineMiniature first, MachineMiniature second) {
        Dimension one = first.getPreferredSize();
        Dimension other = second.getPreferredSize();
        return new Dimension(Math.max(one.width, other.width), Math.max(one.height, other.height));
    }

    /** The unscaled room a side of {@code length} diagram units needs at the opening zoom, within the limits. */
    private static int room(double length, int minimum, int maximum) {
        return (int) Math.clamp(Math.ceil(length * OPENING_ZOOM / FIT_SHARE), minimum, maximum);
    }
}
