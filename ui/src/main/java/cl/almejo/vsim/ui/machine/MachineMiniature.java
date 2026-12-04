package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Dimension;
import java.util.function.Supplier;

/**
 * A machine's diagram for the before / after of the Moore ⇄ Mealy preview: the machine tab's own drawing, read-only,
 * that zooms and pans ({@link MachineDiagramViewer}) and always opens showing the whole machine. Its size is the
 * dialog's to choose ({@link MachineKindChangeSizing}: half the room each, shaped like the diagrams); until then it
 * asks for {@link #MINIMUM_WIDTH} x {@link #MINIMUM_HEIGHT}, following the interface size. The gestures hint goes
 * under it, in the dialog, not as a tooltip over the dialog's text.
 */
final class MachineMiniature extends MachineDiagramViewer {

    private static final long serialVersionUID = 1L;
    /** The least the dialog makes a miniature, unscaled: room for a few states and the zoom bar. */
    static final int MINIMUM_WIDTH = 200;
    static final int MINIMUM_HEIGHT = 120;

    MachineMiniature(StateMachine machine, Supplier<ColorScheme> scheme) {
        super(scheme, machine);
        hintOutside();
        opensWhole();
        setPreferredSize(new Dimension(UIScale.scale(MINIMUM_WIDTH), UIScale.scale(MINIMUM_HEIGHT)));
    }
}
