package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import java.awt.Dimension;
import java.util.function.Supplier;

/**
 * A machine's diagram, small, for the before / after of the Moore ⇄ Mealy preview: the machine tab's own drawing,
 * read-only, that zooms and pans ({@link MachineDiagramViewer}). Its size follows the interface size.
 */
final class MachineMiniature extends MachineDiagramViewer {

    private static final long serialVersionUID = 1L;
    private static final int PREFERRED_WIDTH = 300;
    private static final int PREFERRED_HEIGHT = 190;

    MachineMiniature(StateMachine machine, Supplier<ColorScheme> scheme) {
        super(scheme, machine);
        setPreferredSize(new Dimension(UIScale.scale(PREFERRED_WIDTH), UIScale.scale(PREFERRED_HEIGHT)));
    }
}
