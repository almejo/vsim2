package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import java.awt.Dimension;
import java.awt.Graphics;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * A machine's diagram, small and fitted to the component ({@link MachineDiagramFit}), for the before / after of the
 * Moore ⇄ Mealy preview. It only shows: no selection, no glows, no gestures. The colours are read from the scheme at
 * each paint; its size follows the interface size.
 */
final class MachineMiniature extends JComponent {

    private static final long serialVersionUID = 1L;
    private static final int PREFERRED_WIDTH = 300;
    private static final int PREFERRED_HEIGHT = 190;
    /** Room around the drawing, in pixels at 100 %. */
    private static final double MARGIN = 10;

    private final transient StateMachine machine;
    private final transient MachineDiagramGeometry geometry;
    private final transient Supplier<ColorScheme> scheme;

    MachineMiniature(StateMachine machine, Supplier<ColorScheme> scheme) {
        this.machine = Objects.requireNonNull(machine, "machine");
        this.geometry = MachineDiagramGeometry.of(machine);
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        setPreferredSize(new Dimension(UIScale.scale(PREFERRED_WIDTH), UIScale.scale(PREFERRED_HEIGHT)));
    }

    /** The machine this miniature draws. */
    StateMachine machine() {
        return machine;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        MachineDiagramFit.paint(graphics, getWidth(), getHeight(), MARGIN, machine, geometry, scheme.get(),
                canvas -> { });
    }
}
