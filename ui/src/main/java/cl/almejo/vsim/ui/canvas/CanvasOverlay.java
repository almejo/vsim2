package cl.almejo.vsim.ui.canvas;

import java.awt.Graphics2D;

/** Something painted over the circuit, in document coordinates (8 px per grid unit), before the tool overlay. */
@FunctionalInterface
public interface CanvasOverlay {

    void paint(Graphics2D graphics, RenderState state);

    /**
     * Whether what it paints now may look different on the next frame without it asking for a repaint: it reads the
     * values of the simulation or a clock. While one does, the canvas repaints whole for every change of the
     * simulation; with none it repaints only what changed. True unless the overlay knows better.
     */
    default boolean changesByItself() {
        return true;
    }

    /** {@code painting} as an overlay that looks the same until somebody asks for a repaint. */
    static CanvasOverlay still(CanvasOverlay painting) {
        return new CanvasOverlay() {
            @Override
            public void paint(Graphics2D graphics, RenderState state) {
                painting.paint(graphics, state);
            }

            @Override
            public boolean changesByItself() {
                return false;
            }
        };
    }
}
