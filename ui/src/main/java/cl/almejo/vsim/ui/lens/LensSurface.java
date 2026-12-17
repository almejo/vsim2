package cl.almejo.vsim.ui.lens;

import javax.swing.JComponent;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Something the accessibility lens can magnify: a circuit pane, or the content a view shows instead of its panes (a
 * machine's diagram, offered through a {@link cl.almejo.vsim.ui.window.ContentSlot}). EDT only.
 */
public interface LensSurface {

    /** The component the pointer is over and the lens is painted on. */
    JComponent component();

    /**
     * Paints {@code painter}'s picture over the whole component, in logical pixels, while {@code showing} says so; the
     * runnable takes it back. Showing, it has the scene in it and changes whenever the scene does.
     */
    Runnable addScreenOverlay(BooleanSupplier showing, Consumer<Graphics2D> painter);

    /**
     * Paints the scene as seen {@code factor} times larger around {@code centre} (logical pixels of the component),
     * without the chrome of the component; the caller has clipped {@code screen} to the lens.
     */
    void paintMagnified(Graphics2D screen, Point2D centre, double factor);
}
