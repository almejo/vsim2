package cl.almejo.vsim.ui.export;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.Graphics2D;
import java.util.Optional;

/**
 * What a view shows instead of its circuit panes (a machine's diagram), ready to be painted by the image export, the
 * PDF and the printer as they paint the circuit: a frozen picture, so it never changes while a dialog is open or a
 * page is painted on another thread. Offered through a {@link cl.almejo.vsim.ui.window.ContentSlot} of the view as a
 * {@link Source}. A picture never shows the editing chrome (selection, problems' glows, the active state).
 */
public interface ContentPicture {

    /** The area the picture covers, in grid units (8 pixels each), the margin around it included. */
    Bounds gridBounds();

    /**
     * Paints the picture in document units (pixels at 100 %, the origin where the circuit's is), in {@code scheme}'s
     * colours; with {@code monochrome} in black and white (every colour grey) whatever the scheme.
     */
    void paint(Graphics2D graphics, ColorScheme scheme, boolean monochrome);

    /** Where the exports ask for the picture of what the view shows now. */
    interface Source {

        /** The picture of the content as it is now; empty when it has nothing to draw. EDT only. */
        Optional<ContentPicture> picture();
    }
}
