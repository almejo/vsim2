package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.export.CircuitImage;
import cl.almejo.vsim.ui.export.ContentPicture;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.MonochromeGraphics;
import cl.almejo.vsim.ui.paint.MonochromeScheme;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * A machine's diagram frozen as the image export, the PDF and the printer paint it: its states with their names and
 * Moore outputs, its arrows with their conditions and Mealy outputs, its notes and its texts, as the canvas draws
 * them but without the editing chrome (no selection, no problems' glows, no active state, no type chips). The machine
 * is an immutable value, so the picture never changes after it is taken.
 */
public final class MachineDiagramPicture implements ContentPicture {

    private final StateMachine machine;
    private final Bounds gridBounds;

    private MachineDiagramPicture(StateMachine machine, Bounds gridBounds) {
        this.machine = machine;
        this.gridBounds = gridBounds;
    }

    /** The picture of {@code machine}; empty when it has nothing to draw (no states, notes or texts). */
    public static Optional<ContentPicture> of(StateMachine machine) {
        return MachineElementBounds.ofDiagram(machine).map(bounds -> new MachineDiagramPicture(machine,
                gridBoundsOf(bounds)));
    }

    /** {@code bounds} (diagram pixels) in whole grid units with the image export's margin around them. */
    private static Bounds gridBoundsOf(Rectangle2D bounds) {
        int left = (int) Math.floor(bounds.getMinX() / GridPoint.PIXELS_PER_UNIT) - CircuitImage.MARGIN;
        int top = (int) Math.floor(bounds.getMinY() / GridPoint.PIXELS_PER_UNIT) - CircuitImage.MARGIN;
        int right = (int) Math.ceil(bounds.getMaxX() / GridPoint.PIXELS_PER_UNIT) + CircuitImage.MARGIN;
        int bottom = (int) Math.ceil(bounds.getMaxY() / GridPoint.PIXELS_PER_UNIT) + CircuitImage.MARGIN;
        return new Bounds(left, top, right - left, bottom - top);
    }

    @Override
    public Bounds gridBounds() {
        return gridBounds;
    }

    @Override
    public void paint(Graphics2D graphics, ColorScheme scheme, boolean monochrome) {
        Graphics2D child = (Graphics2D) graphics.create();
        Graphics2D target = monochrome ? new MonochromeGraphics(child) : child;
        try {
            ColorScheme colours = monochrome ? MonochromeScheme.of(scheme) : scheme;
            target.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            target.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            for (MachineNote note : machine.notes()) {
                MachineNotePainting.paint(target, note, colours, 1.0, false);
            }
            for (MachineText text : machine.texts()) {
                MachineTextPainting.paint(target, text, colours);
            }
            MachineDiagramPainter.paint(target, machine, MachineDiagramGeometry.of(machine),
                    new MachineDiagramPainter.Marks(Optional.empty(), new MachineSelection()), colours);
        } finally {
            target.dispose();
        }
    }
}
