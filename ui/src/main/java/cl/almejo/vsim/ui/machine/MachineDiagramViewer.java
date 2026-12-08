package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.canvas.PanLimits;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.canvas.WheelNavigation;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * A machine's diagram, read-only, drawn exactly as the machine tab draws it ({@link MachineScenePainter}: the same
 * colours, problems' glows, labels, notes and fonts, without the editing chrome) and moved like the tab: the same
 * {@link Viewport} and {@link WheelNavigation} (Ctrl+wheel zooms around the pointer, the wheel and a touchpad pan, the
 * middle button drags), plus a left drag to pan, a double click to see everything and the
 * keys «+», «−» and «0». Nothing can be edited. It is the one component behind the conversion steps, the
 * «¿Qué máquina es?» preview and the Moore ⇄ Mealy miniatures, so a diagram too big for its room is never shrunk
 * into letters nobody reads.
 *
 * <p>It opens showing the whole diagram, never past its own size; but never below {@link #READABLE_FLOOR}: a diagram
 * that would need less opens at the floor, centred on its initial state, and the double click then shows all of it
 * ({@link #opensWhole} drops the floor). A bar in the top right corner ({@link MachineZoomBar}) shows the zoom and
 * changes it. The colours are the scheme's of each paint.
 *
 * <p>Two viewers can {@linkplain #moveTogether move together} (the before and after of the Moore ⇄ Mealy preview): they
 * open on the same view of both diagrams, and zooming or panning one gives the other the same zoom and the same point
 * of the diagram in the middle, so the same part of both is compared.
 *
 * <p>The diagram never leaves the view ({@link PanLimits#toFill}): one that fits stays in the middle and cannot be
 * dragged away; a larger one keeps covering the view, its edges coming in no further than {@link #PAN_MARGIN}. While
 * there is something to pan the pointer is the move cursor, as the toolbar's hand on the circuit.
 */
public class MachineDiagramViewer extends JComponent {

    private static final long serialVersionUID = 1L;
    /**
     * The least zoom a diagram opens at: a state's name (19 px at 100 %) is still about 12 px, the size of the
     * interface text. Below it only an explicit «ver todo» goes.
     */
    static final double READABLE_FLOOR = 0.65;
    /** How far in (screen pixels) the edge of a diagram larger than the view may come when it is panned. */
    static final double PAN_MARGIN = 24;
    /** The part of the room a shown diagram fills, as the machine tab's «Zoom para ver todo». */
    static final double FIT_SHARE = 0.9;
    private static final int HINT_PADDING = 6;
    /** Unscaled distance of the zoom bar from the viewer's top and right edges, at 100 %. */
    private static final int BAR_MARGIN = 6;
    private static final String ZOOM_IN = "zoomIn";
    private static final String ZOOM_OUT = "zoomOut";
    private static final String FIT_ALL = "fitAll";

    private final transient Viewport viewport = new Viewport();
    private final MachineZoomBar zoomBar = new MachineZoomBar(new BarTarget());
    private final transient Supplier<ColorScheme> scheme;
    private transient StateMachine machine;
    private transient MachineDiagramGeometry geometry;
    /** The machine's problems, which glow as on its tab (the machine never changes once shown). */
    private transient MachineGlows glows = MachineGlows.NONE;
    /** Where the diagram is, in diagram units; empty when it has nothing to draw. */
    private transient Optional<Rectangle2D> diagramBounds = Optional.empty();
    /** Where a drag started, while one pans the view; null otherwise. */
    private transient Point2D panFrom;
    /** Whether the user moved the view: a resize then leaves it alone instead of opening again. */
    private boolean moved;
    /** Whether the gestures hint is this viewer's own (its tooltip and a corner line), not a line beside it. */
    private boolean hintInside = true;
    /** The least zoom it opens at: {@link #READABLE_FLOOR}, or none for a viewer that {@link #opensWhole}. */
    private double openingFloor = READABLE_FLOOR;
    /** The viewers that move with this one, itself included (only itself unless {@link #moveTogether} joined it). */
    private transient List<MachineDiagramViewer> together = List.of(this);

    @SuppressWarnings("this-escape")
    public MachineDiagramViewer(Supplier<ColorScheme> scheme, StateMachine machine) {
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        setOpaque(true);
        setFocusable(true);
        setToolTipText(Messages.text("machine.viewer.hint"));
        viewport.addChangeListener(this::viewChanged);
        MouseAdapter mouse = new Mouse();
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        bindKeys();
        add(zoomBar);
        show(machine);
    }

    /** The machine drawn now. */
    final StateMachine machine() {
        return machine;
    }

    /** Draws {@code newMachine} from now on, opening on it as if it had just been shown. */
    final void show(StateMachine newMachine) {
        machine = Objects.requireNonNull(newMachine, "newMachine");
        geometry = MachineDiagramGeometry.of(newMachine);
        glows = MachineGlows.of(MachineChecks.check(newMachine).stream().filter(this::glowsFor).toList());
        diagramBounds = MachineElementBounds.ofDiagram(newMachine);
        moved = false;
        open();
        viewChanged();
    }

    /**
     * The gestures hint is shown beside the viewer, as a line of its own ({@link MachineKindChangePanel}): no tooltip
     * over the text around it and no line in a corner.
     */
    final void hintOutside() {
        hintInside = false;
        setToolTipText(null);
        repaint();
    }

    /** The view's zoom and pan: diagram units to screen pixels. */
    final Viewport viewport() {
        return viewport;
    }

    /** The «− NN % + ⤢» bar in the top right corner. */
    final MachineZoomBar zoomBar() {
        return zoomBar;
    }

    /**
     * It always opens showing the whole diagram, however small that makes it (the Moore ⇄ Mealy miniatures, whose
     * dialog is sized to the screen): the zoom bar and the gestures bring it closer.
     */
    final void opensWhole() {
        openingFloor = 0;
        reopen();
    }

    /**
     * {@code first} and {@code second} move together from now on: they open on the same view, which shows both
     * diagrams whole, and a zoom or a pan of one is the other's too (same zoom, same point of the diagram in the
     * middle). Both keep their diagram within the limits of the two diagrams together.
     */
    static void moveTogether(MachineDiagramViewer first, MachineDiagramViewer second) {
        List<MachineDiagramViewer> pair = List.of(first, second);
        first.together = pair;
        second.together = pair;
        first.reopen();
    }

    final MachineDiagramGeometry geometry() {
        return geometry;
    }

    /** The glows the diagram is drawn with. */
    final MachineGlows glows() {
        return glows;
    }

    /**
     * Shows all the diagram, as large as the room lets it (never less than the viewport's smallest zoom); viewers that
     * move together all show all of both diagrams, at the same zoom.
     */
    final void fitAll() {
        sharedBounds().ifPresent(bounds -> {
            double zoom = sharedFitZoom(bounds);
            showingViewers().forEach(viewer -> viewer.showCentred(bounds.getCenterX(), bounds.getCenterY(), zoom));
        });
    }

    /**
     * The states drawn with a dashed outline (the unreachable ones of the «¿Qué máquina es?» preview); none here. The
     * shared painter draws them, so the viewer never draws a part of the diagram itself.
     */
    Set<String> dashedStateIds() {
        return Set.of();
    }

    /**
     * Whether {@code finding} makes its elements glow. «Unreachable state» does not for the states drawn dashed: the
     * dashes and their «sin alcanzar» already say it, and a ring and badge on top would say it twice.
     */
    private boolean glowsFor(MachineFinding finding) {
        return finding.kind() != MachineFinding.Kind.UNREACHABLE_STATE
                || !dashedStateIds().containsAll(finding.stateIds());
    }

    /**
     * The zoom that shows {@code bounds} whole in {@link #FIT_SHARE} of the room, and clear of the zoom bar: the height
     * left for it is short of the bar's strip above and below, so a label at the diagram's top is never under the bar
     * (in a viewer too low for that, only the share counts).
     */
    private double fitZoom(Rectangle2D bounds) {
        double clearOfTheBar = getHeight() - 2.0 * zoomBarStrip();
        double height = clearOfTheBar > 0 ? Math.min(getHeight() * FIT_SHARE, clearOfTheBar) : getHeight() * FIT_SHARE;
        return Viewport.clampZoom(Math.min(getWidth() * FIT_SHARE / Math.max(bounds.getWidth(), 1),
                height / Math.max(bounds.getHeight(), 1)));
    }

    /** How tall the strip at the top that the zoom bar covers is, its margin included, in screen pixels. */
    final int zoomBarStrip() {
        return UIScale.scale(BAR_MARGIN) + zoomBar.getPreferredSize().height;
    }

    /** The zoom that shows {@code bounds} whole in every viewer that moves with this one and has room. */
    private double sharedFitZoom(Rectangle2D bounds) {
        return showingViewers().stream().mapToDouble(viewer -> viewer.fitZoom(bounds)).min()
                .orElseGet(() -> fitZoom(bounds));
    }

    /** Where the diagrams of the viewers that move together are, all of them (only this one's when alone). */
    final Optional<Rectangle2D> sharedBounds() {
        Rectangle2D union = null;
        for (MachineDiagramViewer viewer : together) {
            if (viewer.diagramBounds.isPresent()) {
                Rectangle2D bounds = viewer.diagramBounds.get();
                union = union == null ? bounds : union.createUnion(bounds);
            }
        }
        return Optional.ofNullable(union);
    }

    /** The viewers that move with this one (itself included) that have room to show something. */
    private List<MachineDiagramViewer> showingViewers() {
        return together.stream().filter(MachineDiagramViewer::hasRoom).toList();
    }

    private boolean hasRoom() {
        return getWidth() > 0 && getHeight() > 0;
    }

    private void showCentred(double centreX, double centreY, double zoom) {
        viewport.showAt(zoom, centreX / GridPoint.PIXELS_PER_UNIT, centreY / GridPoint.PIXELS_PER_UNIT, getWidth(),
                getHeight());
    }

    /**
     * The opening view: all of it when that is readable, else the floor around the initial state (as near the middle
     * as the diagram's limits let it: an initial state at the edge leaves no empty room beside the diagram).
     */
    private void open() {
        Optional<Rectangle2D> shared = sharedBounds();
        if (shared.isEmpty() || !hasRoom()) {
            return;
        }
        Rectangle2D bounds = shared.get();
        double fit = sharedFitZoom(bounds);
        List<MachineDiagramViewer> opening = showingViewers().stream().filter(viewer -> !viewer.moved).toList();
        if (fit >= openingFloor) {
            opening.forEach(viewer -> viewer.showCentred(bounds.getCenterX(), bounds.getCenterY(), Math.min(1.0, fit)));
            return;
        }
        Point2D centre = machine.initialStateId().map(geometry::centre)
                .orElseGet(() -> new Point2D.Double(bounds.getCenterX(), bounds.getCenterY()));
        for (MachineDiagramViewer viewer : opening) {
            viewer.showCentred(centre.getX(), centre.getY(), openingFloor);
            viewer.keepInView();
        }
    }

    /** Opens again unless the user already moved the view (the opening rules changed). */
    private void reopen() {
        if (!moved) {
            open();
        }
    }

    /**
     * The user moved the view: from now on a resize leaves it, and the diagram is brought back if it left. The
     * viewers that move with this one take the same zoom and the same point of the diagram in the middle.
     */
    private void navigated() {
        moved = true;
        keepInView();
        Point2D centre = viewport.screenToGrid(getWidth() / 2.0, getHeight() / 2.0);
        for (MachineDiagramViewer viewer : together) {
            if (viewer != this) {
                viewer.follow(viewport.zoom(), centre);
            }
        }
    }

    /**
     * Takes the view of the viewer that moves with this one: {@code zoom}, with grid point {@code centre} in the
     * middle.
     */
    private void follow(double zoom, Point2D centre) {
        moved = true;
        if (hasRoom()) {
            viewport.showAt(zoom, centre.getX(), centre.getY(), getWidth(), getHeight());
            keepInView();
        }
    }

    /** Pans the diagram back where it may be ({@link PanLimits#toFill}), the diagrams that move together as one. */
    private void keepInView() {
        if (hasRoom()) {
            sharedBounds().ifPresent(bounds -> PanLimits.keepFilling(viewport, bounds, getWidth(), getHeight(),
                    PAN_MARGIN));
        }
    }

    /** The view moved: it repaints, and the pointer says whether there is something to pan. */
    private void viewChanged() {
        zoomBar.showZoom(viewport.zoom());
        setCursor(Cursor.getPredefinedCursor(canPan() ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR));
        repaint();
    }

    /** Whether the diagram is larger than the view on some side, so a drag or the wheel moves it. */
    private boolean canPan() {
        return sharedBounds().filter(bounds -> PanLimits.canPan(PanLimits.onScreen(viewport, bounds), getWidth(),
                getHeight())).isPresent();
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        boolean resized = width != getWidth() || height != getHeight();
        super.setBounds(x, y, width, height);
        if (!resized) {
            return;
        }
        placeZoomBar();
        if (moved) {
            keepInView();
        } else {
            open();
        }
        viewChanged();
    }

    @Override
    public void doLayout() {
        placeZoomBar();
    }

    /** The zoom bar at its own size in the top right corner. */
    private void placeZoomBar() {
        Dimension size = zoomBar.getPreferredSize();
        int margin = UIScale.scale(BAR_MARGIN);
        zoomBar.setBounds(Math.max(0, getWidth() - size.width - margin), margin, size.width, size.height);
    }

    private void bindKeys() {
        bind(ZOOM_IN, this::zoomInAtCentre, KeyStroke.getKeyStroke('+'), KeyStroke.getKeyStroke('='),
                KeyStroke.getKeyStroke(KeyEvent.VK_ADD, 0));
        bind(ZOOM_OUT, this::zoomOutAtCentre, KeyStroke.getKeyStroke('-'),
                KeyStroke.getKeyStroke(KeyEvent.VK_SUBTRACT, 0));
        bind(FIT_ALL, this::showEverything, KeyStroke.getKeyStroke('0'),
                KeyStroke.getKeyStroke(KeyEvent.VK_NUMPAD0, 0));
    }

    /** «+», or the bar's «+»: a step closer around the middle of the view. */
    private void zoomInAtCentre() {
        viewport.zoomIn(getWidth() / 2.0, getHeight() / 2.0);
        navigated();
    }

    /** «−», or the bar's «−»: a step away around the middle of the view. */
    private void zoomOutAtCentre() {
        viewport.zoomOut(getWidth() / 2.0, getHeight() / 2.0);
        navigated();
    }

    /** «0», the double click or the bar's «Ver todo»: all of the diagram, chosen by the user. */
    private void showEverything() {
        fitAll();
        showingViewers().forEach(viewer -> viewer.moved = true);
    }

    private void bind(String name, Runnable action, KeyStroke... keys) {
        for (KeyStroke key : keys) {
            getInputMap(WHEN_FOCUSED).put(key, name);
        }
        getActionMap().put(name, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        ColorScheme colours = scheme.get();
        Graphics2D canvas = (Graphics2D) graphics.create();
        try {
            MachineScenePainter.paintBoard(canvas, getWidth(), getHeight(), colours);
            Graphics2D diagram = (Graphics2D) canvas.create();
            try {
                diagram.transform(viewport.documentTransform());
                MachineScenePainter.paint(diagram, MachineScenePainter.Scene.readOnly(machine, geometry, glows,
                        viewport.zoom()).withDashedStates(dashedStateIds()), colours);
            } finally {
                diagram.dispose();
            }
            if (hintInside) {
                paintHint(canvas, colours);
            }
        } finally {
            canvas.dispose();
        }
    }

    /** The hint line in a corner, when the room is wide enough for it (the tooltip says it always). */
    private void paintHint(Graphics2D canvas, ColorScheme colours) {
        String hint = Messages.text("machine.viewer.hint");
        FontMetrics metrics = canvas.getFontMetrics(getFont());
        int width = metrics.stringWidth(hint) + 2 * HINT_PADDING;
        if (width > getWidth() - 2 * HINT_PADDING || getHeight() < 3 * metrics.getHeight()) {
            return;
        }
        canvas.setFont(getFont());
        int top = getHeight() - metrics.getHeight() - HINT_PADDING;
        canvas.setColor(MachineColors.background(colours));
        canvas.fillRect(0, top, width, metrics.getHeight() + HINT_PADDING);
        canvas.setColor(MachineColors.muted(colours));
        canvas.drawString(hint, HINT_PADDING, top + metrics.getAscent());
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(1, 1);
    }

    /** The bar's buttons: the same as the keys «−», «+» and «0». */
    private final class BarTarget implements MachineZoomBar.Target {

        @Override
        public void zoomOut() {
            zoomOutAtCentre();
        }

        @Override
        public void zoomIn() {
            zoomInAtCentre();
        }

        @Override
        public void fitAll() {
            showEverything();
        }
    }

    /** Wheel, drag and double click, the machine tab's way. */
    private final class Mouse extends MouseAdapter {

        @Override
        public void mouseWheelMoved(MouseWheelEvent event) {
            WheelNavigation.wheel(viewport, event);
            navigated();
        }

        @Override
        public void mousePressed(MouseEvent event) {
            if (WheelNavigation.isExtraButton(event)) {
                WheelNavigation.scrollSideways(viewport, event.getButton());
                navigated();
                return;
            }
            requestFocusInWindow();
            if (SwingUtilities.isLeftMouseButton(event) || SwingUtilities.isMiddleMouseButton(event)) {
                panFrom = event.getPoint();
            }
        }

        @Override
        public void mouseDragged(MouseEvent event) {
            if (panFrom != null) {
                viewport.panBy(event.getX() - panFrom.getX(), event.getY() - panFrom.getY());
                panFrom = event.getPoint();
                navigated();
            }
        }

        @Override
        public void mouseReleased(MouseEvent event) {
            panFrom = null;
        }

        @Override
        public void mouseClicked(MouseEvent event) {
            if (SwingUtilities.isLeftMouseButton(event) && event.getClickCount() == 2) {
                showEverything();
            }
        }
    }
}
