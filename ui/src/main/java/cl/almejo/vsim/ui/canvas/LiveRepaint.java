package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.ui.canvas.CircuitRenderer.PassingLook;

import javax.swing.JComponent;
import javax.swing.RepaintManager;
import javax.swing.SwingUtilities;
import java.awt.GraphicsConfiguration;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Paints again only the pieces of a pane a new snapshot changed, or asks for the whole pane when that is not certain
 * or costs the same.
 *
 * <p>Swing joins the dirty rectangles of a component into one, which with a wire at each end is the whole pane, so
 * each piece is painted at once, on its own ({@link JComponent#paintImmediately(Rectangle)}). Nothing has to be told
 * apart later: what anybody else asked to repaint stays in Swing's own list and is painted in its turn, with the same
 * snapshot. Between two calls every pixel of the pane shows the snapshot displayed, or is in that list. EDT only.
 */
final class LiveRepaint {

    /** The pane as Swing paints it; a test has a picture instead. */
    interface Surface {

        /** Asks for a paint of the whole pane, later. */
        void repaintWhole();

        /** Asks for a paint of {@code area}, later. */
        void repaint(Rectangle area);

        /** Whether everything seen of the pane is going to be painted anyway. */
        boolean isWholeRepaintPending();

        /** Paints {@code piece} now. */
        void paintNow(Rectangle piece);

        /** The pane's pixels to the window's device pixels. */
        AffineTransform toDevice();
    }

    /** How close to a whole number of device pixels an edge counts as whole. */
    private static final double WHOLE = 1e-3;
    /** Enough for any scale in tenths or quarters. */
    private static final int MOST_STEPS_TO_WHOLE = 10;

    private final CircuitRenderer renderer;
    private Surface surface;
    /** The frame of the last paint of everything seen; null when there is none to add pieces to. */
    private CanvasFrame paintedWhole;
    private LivePlaces places;
    /** What the pieces being painted show; empty while none is. */
    private Optional<RenderState> paintingPieces = Optional.empty();
    /** The passing looks before the paint under way. */
    private Map<ElementId, PassingLook> looksBefore = Map.of();

    LiveRepaint(JComponent pane, CircuitRenderer renderer) {
        this.renderer = renderer;
        this.surface = new SwingSurface(pane);
    }

    /** For tests: paints on {@code other}. */
    void useSurface(Surface other) {
        surface = Objects.requireNonNull(other, "other");
    }

    /** The pane is no longer seen: what it shows is not kept up to date, so the next change asks for everything. */
    void forget() {
        paintedWhole = null;
        places = null;
    }

    /**
     * The pane displays the snapshot of {@code now} instead of the one of {@code before}. {@code onlyValues}: nothing
     * else it paints may look different (no gesture's preview, no overlay that changes by itself).
     */
    void snapshotChanged(CanvasFrame before, CanvasFrame now, boolean onlyValues) {
        if (!onlyValues || paintedWhole == null || !paintedWhole.differsOnlyInValues(now)
                || !sameProblems(before, now)) {
            repaintWhole();
            return;
        }
        if (surface.isWholeRepaintPending()) {
            return;
        }
        if (places == null || !places.areOf(now)) {
            places = new LivePlaces(now, renderer);
        }
        RepaintPieces pieces = new RepaintPieces(new Rectangle(now.size()));
        AffineTransform documentToDevice = surface.toDevice();
        documentToDevice.concatenate(now.documentToScreen());
        places.addChangedBetween(before, now, documentToDevice, pieces);
        if (pieces.takeMostOfThePane()) {
            repaintWhole();
        } else {
            paint(pieces.pieces().stream().map(this::toWholeDevicePixels).toList(), now);
        }
    }

    /** Whether both belong to the netlist shown and mark the same wires and parts. */
    private static boolean sameProblems(CanvasFrame before, CanvasFrame now) {
        long token = now.state().netlistToken();
        return before.state().snapshot().token() == token && now.state().snapshot().token() == token
                && before.state().snapshot().problems().equals(now.state().snapshot().problems());
    }

    /**
     * {@code piece} grown to edges between two device pixels (a screen at 125 or 150 % has some in the middle of one):
     * Java 2D rounds the clips a part draws in, some of them outwards, so on any other edge a part would land on a
     * pixel the background did not clear, darker at every frame.
     */
    private Rectangle toWholeDevicePixels(Rectangle piece) {
        Point2D scale = surface.toDevice().deltaTransform(new Point2D.Double(1, 1), null);
        Point2D origin = surface.toDevice().transform(new Point2D.Double(), null);
        int left = toWholeDevicePixel(piece.x, -1, origin.getX(), scale.getX());
        int top = toWholeDevicePixel(piece.y, -1, origin.getY(), scale.getY());
        int right = toWholeDevicePixel(piece.x + piece.width, 1, origin.getX(), scale.getX());
        int bottom = toWholeDevicePixel(piece.y + piece.height, 1, origin.getY(), scale.getY());
        return new Rectangle(left, top, right - left, bottom - top);
    }

    /** The first of {@code edge} and those {@code step} by {@code step} from it that is between device pixels. */
    private static int toWholeDevicePixel(int edge, int step, double origin, double scale) {
        int moved = edge;
        for (int tries = 0; tries < MOST_STEPS_TO_WHOLE; tries++) {
            double onDevice = origin + moved * scale;
            if (Math.abs(onDevice - Math.rint(onDevice)) < WHOLE) {
                return moved;
            }
            moved += step;
        }
        return edge;
    }

    /** Something the frame shows besides the snapshot changed: everything is painted again. */
    void repaintWhole() {
        paintedWhole = null; // until it is painted, every change asks for the same
        surface.repaintWhole();
    }

    private void paint(List<Rectangle> pieces, CanvasFrame frame) {
        if (pieces.isEmpty()) {
            return;
        }
        Map<ElementId, PassingLook> before = renderer.passingLooks();
        boolean painted = false;
        paintingPieces = Optional.of(frame.state());
        try {
            pieces.forEach(surface::paintNow);
            painted = true;
        } finally {
            paintingPieces = Optional.empty();
            if (!painted) {
                repaintWhole(); // a painter failed: the pieces left still show the old snapshot
            }
        }
        repaintLeftHalfDone(before, pieces, frame);
    }

    /** What the piece being painted shows, worked out once for all of them; empty outside of one. */
    Optional<RenderState> pieceState() {
        return paintingPieces;
    }

    /** A paint of the pane starts. */
    void paintStarts() {
        if (paintingPieces.isEmpty()) {
            looksBefore = renderer.passingLooks();
        }
    }

    /**
     * The pane painted {@code frame} inside {@code clip}, which has {@code everything} seen of it or not; empty when
     * what was painted is not the pane on the screen (a capture).
     */
    void painted(CanvasFrame frame, Optional<Rectangle> clip, Rectangle everything) {
        if (paintingPieces.isPresent()) {
            return;
        }
        if (clip.isPresent() && !everything.isEmpty() && clip.get().contains(everything)) {
            paintedWhole = frame;
        } else {
            repaintLeftHalfDone(looksBefore, clip.stream().toList(), frame);
        }
        looksBefore = Map.of();
    }

    /**
     * Asks for the parts that look different from {@code before} since {@code painted}, when no painted rectangle has
     * them entire: a light that went out with time in one corner is still on in the rest.
     */
    private void repaintLeftHalfDone(Map<ElementId, PassingLook> before, List<Rectangle> painted, CanvasFrame frame) {
        Map<ElementId, PassingLook> after = renderer.passingLooks();
        Set<ElementId> passing = new HashSet<>(before.keySet());
        passing.addAll(after.keySet());
        Rectangle pane = new Rectangle(frame.size());
        for (ElementId id : passing) {
            PassingLook old = before.get(id);
            PassingLook now = after.get(id);
            if (old != null && now != null && old.look().equals(now.look())) {
                continue;
            }
            Rectangle area = onPane(old == null ? now : old, frame).intersection(pane);
            if (!area.isEmpty() && painted.stream().noneMatch(rectangle -> rectangle.contains(area))) {
                surface.repaint(area);
            }
        }
    }

    private static Rectangle onPane(PassingLook look, CanvasFrame frame) {
        Rectangle2D area = frame.documentToScreen().createTransformedShape(look.documentArea()).getBounds2D();
        return area.getBounds();
    }

    /** The pane itself. */
    private record SwingSurface(JComponent pane) implements Surface {

        @Override
        public void repaintWhole() {
            pane.repaint();
        }

        @Override
        public void repaint(Rectangle area) {
            pane.repaint(area);
        }

        @Override
        public boolean isWholeRepaintPending() {
            Rectangle seen = pane.getVisibleRect();
            return !seen.isEmpty() && RepaintManager.currentManager(pane).getDirtyRegion(pane).contains(seen);
        }

        @Override
        public void paintNow(Rectangle piece) {
            pane.paintImmediately(piece);
        }

        @Override
        public AffineTransform toDevice() {
            GraphicsConfiguration configuration = pane.getGraphicsConfiguration();
            AffineTransform toDevice = configuration == null ? new AffineTransform()
                    : configuration.getDefaultTransform();
            Window window = SwingUtilities.getWindowAncestor(pane);
            if (window != null) {
                Point corner = SwingUtilities.convertPoint(pane, 0, 0, window);
                toDevice.translate(corner.x, corner.y);
            }
            return toDevice;
        }
    }
}
