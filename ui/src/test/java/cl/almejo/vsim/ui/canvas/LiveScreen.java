package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.ui.app.OpenDocument;

import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A {@link PaintedCanvas} whose changes are painted as on a screen: the pieces at once, and later, in
 * {@link #catchUp}, what was left for Swing, joined into one rectangle as Swing joins it.
 */
final class LiveScreen implements LiveRepaint.Surface {

    private static final int MOTION_MARGIN = 2;
    private static final int MOST_TURNS = 20;

    final PaintedCanvas painted;
    /** The pieces painted since the last {@link #catchUp}. */
    final List<Rectangle> pieces = new ArrayList<>();
    /** What waits for Swing; null for nothing. */
    Rectangle pending;
    int wholes;
    /** Whether painting a piece breaks. */
    boolean failing;
    /** How many times Swing had its turn in the last {@link #catchUp}. */
    int turns;

    LiveScreen(OpenDocument openDocument, double deviceScale) {
        painted = new PaintedCanvas(openDocument, deviceScale);
        painted.canvas.useLiveSurface(this);
    }

    @Override
    public void repaintWhole() {
        wholes++;
        repaint(new Rectangle(PaintedCanvas.WIDTH, PaintedCanvas.HEIGHT));
    }

    @Override
    public void repaint(Rectangle area) {
        pending = pending == null ? new Rectangle(area) : pending.union(area);
    }

    @Override
    public boolean isWholeRepaintPending() {
        return pending != null && pending.contains(new Rectangle(PaintedCanvas.WIDTH, PaintedCanvas.HEIGHT));
    }

    @Override
    public void paintNow(Rectangle piece) {
        pieces.add(piece);
        if (failing) {
            throw new IllegalStateException("a painter that fails");
        }
        painted.paintArea(piece);
    }

    @Override
    public AffineTransform toDevice() {
        return AffineTransform.getScaleInstance(painted.deviceScale, painted.deviceScale);
    }

    /** What the canvas's animation clock does: asks for the moving parts whose moment is over. */
    void animate() {
        long now = painted.renderer.terminalNow();
        for (CircuitRenderer.TerminalMotion motion : painted.renderer.terminalMotions()) {
            if (now >= motion.nextChangeNanos()) {
                Rectangle area = painted.canvas.viewport().documentTransform()
                        .createTransformedShape(motion.documentArea()).getBounds();
                area.grow(MOTION_MARGIN, MOTION_MARGIN);
                repaint(area);
            }
        }
    }

    /** Swing's turn: paints what waits for it, and what that paint asks for. */
    void catchUp() {
        pieces.clear();
        turns = 0;
        while (pending != null) {
            turns++;
            assertThat(turns).as("paints that ask for one another").isLessThan(MOST_TURNS);
            Rectangle area = pending;
            pending = null;
            painted.paintArea(area);
        }
    }
}
