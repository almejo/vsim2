package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.LedMatrixTypes;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.StickyNote;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.AppPreferences.GridStyle;
import cl.almejo.vsim.ui.frames.FramePainter;
import cl.almejo.vsim.ui.memory.MemoryActivity;
import cl.almejo.vsim.ui.memory.MemoryNames;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.ComponentDrawing;
import cl.almejo.vsim.ui.paint.ComponentPainter;
import cl.almejo.vsim.ui.paint.FallbackText;
import cl.almejo.vsim.ui.paint.GamePadPainter;
import cl.almejo.vsim.ui.paint.KeyboardPainter;
import cl.almejo.vsim.ui.paint.LedMatrixGlow;
import cl.almejo.vsim.ui.paint.LedMatrixPainter;
import cl.almejo.vsim.ui.paint.MemoryLights;
import cl.almejo.vsim.ui.paint.MemoryPainter;
import cl.almejo.vsim.ui.paint.MonochromeGraphics;
import cl.almejo.vsim.ui.paint.MonochromeScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.paint.PainterSupport;
import cl.almejo.vsim.ui.paint.PixelScreenPainter;
import cl.almejo.vsim.ui.paint.PixelScreenRaster;
import cl.almejo.vsim.ui.paint.SignalColors;
import cl.almejo.vsim.ui.paint.TerminalAnimation;
import cl.almejo.vsim.ui.paint.TerminalLook;
import cl.almejo.vsim.ui.paint.TerminalMoment;
import cl.almejo.vsim.ui.paint.TerminalPainter;
import cl.almejo.vsim.ui.paint.TerminalScreenRaster;
import cl.almejo.vsim.ui.paint.TextFonts;
import cl.almejo.vsim.ui.paint.TunnelPainter;
import cl.almejo.vsim.ui.paint.TunnelShape;
import cl.almejo.vsim.ui.paint.UartPainter;
import cl.almejo.vsim.ui.paint.WireState;
import cl.almejo.vsim.ui.sticky.StickyNoteLayout;
import cl.almejo.vsim.ui.sticky.StickyNotePainter;
import cl.almejo.vsim.ui.terminal.TerminalActivity;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/** Paints a circuit. {@link #paint} and {@link #paintGhost} work in document coordinates (8 px per grid unit). */
public final class CircuitRenderer {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final BasicStroke WIRE = new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final BasicStroke CONFLICT_WIRE = new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final BasicStroke BUS_WIRE = new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final BasicStroke SELECTED_WIRE = new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final BasicStroke CONFLICT_OUTLINE = new BasicStroke(1.5f, BasicStroke.CAP_BUTT,
            BasicStroke.JOIN_MITER, 10f, new float[]{4f, 3f}, 0f);
    /** The glow under a problem wire is this much wider than the wire's own stroke, in document pixels. */
    private static final BasicStroke PROBLEM_GLOW = new BasicStroke(12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final float SELECTION_OUTLINE_WIDTH = 1.5f;
    private static final BasicStroke MISMATCH_WIRE = new BasicStroke(4.5f, BasicStroke.CAP_BUTT,
            BasicStroke.JOIN_ROUND, 10f, new float[]{6f, 4f}, 0f);
    /** Where a mismatched pin's width is written, from the pin, in document pixels. */
    private static final double PIN_WIDTH_OFFSET = 4;
    private static final double JUNCTION_RADIUS = 3.5;
    private static final double BUS_JUNCTION_RADIUS = 5;
    private static final double HALO_RADIUS = 7;
    /** How much bigger than the pin dot the mark of an open pin is, so its hole is obvious and covers the dot. */
    private static final double OPEN_PIN_MARGIN = 1;
    private static final double OPEN_PIN_RADIUS = PainterSupport.PIN_DOT_RADIUS + OPEN_PIN_MARGIN;
    private static final double OPEN_BUS_PIN_HALF_SIDE = PainterSupport.BUS_PIN_HALF_SIDE + OPEN_PIN_MARGIN;
    private static final BasicStroke OPEN_PIN_RING = new BasicStroke(1f);
    private static final double OUTLINE_GAP = 3;
    /** Grid units around a piece that may still show (its pins, rings and outlines) when the piece itself does not. */
    private static final double PIECE_MARGIN = 1;
    /** Grid units a component's label may stick out of its bounds. */
    private static final double LABEL_MARGIN = 30;
    /** Terminal screen pictures kept at most: a few megabytes each at usual zooms, 16 MB at most (32 while fading). */
    private static final int MAXIMUM_TERMINAL_SCREENS = 16;

    private final JunctionCache junctionCache = new JunctionCache();
    private final PlacedTypes placedTypes = new PlacedTypes();
    private final CrossingCache crossingCache = new CrossingCache();
    private final ComponentTypeRegistry registry;
    private final PainterRegistry painters;
    private final Appearance appearance;
    private final HighlightCache highlights;
    private final BusTags busTags = new BusTags();
    private final ConnectionPoints connectionPoints;
    /** Which memory lights this view shows: each kept on a little while after its access. */
    private MemoryActivity memoryActivity = new MemoryActivity();
    /** What this view animates on each Terminal: blink, Automan's star, last character's glow, persistence. */
    private TerminalActivity terminalActivity = new TerminalActivity();
    /** How lit each Matriz LED with «Brillo que se apaga» looks in this view (it fades from frame to frame). */
    private LedMatrixGlow ledMatrixGlow = new LedMatrixGlow();
    private BooleanSupplier motionGate = () -> true;
    /**
     * The moving parts of the paints so far, by component (a Terminal's blink, a Matriz LED fading); a part painted
     * still leaves.
     */
    private final Map<ElementId, TerminalMotion> terminalMotions = new LinkedHashMap<>();
    /** The memories whose last paint had a light on, with the lights. */
    private final Map<ElementId, PassingLook> litMemories = new HashMap<>();
    /** The picture of each Terminal's screen this view keeps, so a moving frame blits it instead of every glyph. */
    private final Map<ElementId, TerminalScreenRaster> terminalScreens = new HashMap<>();
    /** The picture of each pixel screen this view shows, shared with the other views of the same screen. */
    private final ShownPixelScreens pixelScreens = new ShownPixelScreens();

    public CircuitRenderer(ComponentTypeRegistry registry, PainterRegistry painters, ColorScheme scheme) {
        this(registry, painters, new Appearance(scheme));
    }

    public CircuitRenderer(ComponentTypeRegistry registry, PainterRegistry painters, Appearance appearance) {
        this.registry = registry;
        this.painters = painters;
        this.appearance = appearance;
        this.highlights = new HighlightCache(registry);
        this.connectionPoints = new ConnectionPoints(registry);
    }

    /** For tests: the memory lights follow {@code nanoClock} instead of the system's clock. */
    void useMemoryClock(LongSupplier nanoClock) {
        memoryActivity = new MemoryActivity(nanoClock);
    }

    /** For tests: the Matriz LED's afterglow follows {@code nanoClock} instead of the system's clock. */
    void useAfterglowClock(LongSupplier nanoClock) {
        ledMatrixGlow = new LedMatrixGlow(nanoClock);
    }

    /** For tests: the terminals' animation follows {@code nanoClock} instead of the system's clock. */
    void useTerminalClock(LongSupplier nanoClock) {
        terminalActivity = new TerminalActivity(nanoClock);
    }

    /**
     * Whether the parts may move on this view now (the canvas: its window is active and Preferencias ▸ «Animaciones»
     * is «Sí»); when not, a Terminal shows its cursor on and Automan's star still, but keeps its screen effect.
     */
    void useMotionGate(BooleanSupplier gate) {
        motionGate = Objects.requireNonNull(gate, "gate");
    }

    /** The clock the terminals' animation reads. */
    long terminalNow() {
        return terminalActivity.now();
    }

    /**
     * The terminals and LED matrices whose last paint will look different later without a new snapshot (a blink,
     * Automan's star, a glow, a fading picture, a LED fading out), each with the area that moves; what the canvas's
     * animation clock repaints.
     */
    List<TerminalMotion> terminalMotions() {
        return List.copyOf(terminalMotions.values());
    }

    /** How many Terminal screens this view keeps a picture of. */
    int terminalScreenPictures() {
        return terminalScreens.size();
    }

    /** How many pixel screens this view keeps a picture of. */
    int pixelScreenPictures() {
        return pixelScreens.size();
    }

    /** Lets go of what is only worth keeping while the view is seen; the next paint makes it again. */
    void viewHidden() {
        pixelScreens.forgetAll();
    }

    /**
     * A Terminal that moves: {@code documentArea} in document pixels, repainted when the clock reaches
     * {@code nextChangeNanos}.
     */
    record TerminalMotion(Rectangle2D documentArea, long nextChangeNanos) {
    }

    /**
     * How a part that changes with the clock looked when it was last painted: {@code look} tells one look from
     * another, {@code documentArea} (document pixels) is what shows it.
     */
    record PassingLook(Rectangle2D documentArea, Object look) {
    }

    /**
     * The look of each part that changes with the clock and was not at rest in its last paint: the moving ones
     * ({@link #terminalMotions}) and the memories with a light on. Any paint brings a part up to date, also one that
     * only touches a corner of it: the canvas compares them around a paint to know what it left half done.
     */
    Map<ElementId, PassingLook> passingLooks() {
        Map<ElementId, PassingLook> looks = new HashMap<>(litMemories);
        terminalMotions.forEach((id, motion) -> looks.put(id,
                new PassingLook(motion.documentArea(), motion.nextChangeNanos())));
        return looks;
    }

    /** The memories with a light that goes out when they are next painted, at {@code simulationTime}. */
    List<ElementId> memoriesGoingOut(long simulationTime) {
        return litMemories.keySet().stream()
                .filter(memory -> memoryActivity.isOver(memory.value(), simulationTime)).toList();
    }

    /** The scheme in use right now; it changes when the user picks another one. */
    public ColorScheme scheme() {
        return appearance.scheme();
    }

    /** The highlights and bus points of the last frame, shared with the canvas so it does not work them out again. */
    public HighlightCache highlights() {
        return highlights;
    }

    /** {@link #paintBackground(Graphics2D, Viewport, int, int, GridStyle, int)} with the default 2-unit lines. */
    public void paintBackground(Graphics2D graphics, Viewport viewport, int width, int height, GridStyle style) {
        paintBackground(graphics, viewport, width, height, style, AppPreferences.DEFAULT_GRID_LINE_SPACING);
    }

    /**
     * Background and grid in {@code style} (dots, lines every {@code lineSpacing} units or nothing), in screen
     * coordinates. Editor chrome only: image export and the PDF paint their own background and never call this.
     */
    public void paintBackground(Graphics2D graphics, Viewport viewport, int width, int height, GridStyle style,
                                int lineSpacing) {
        ColorScheme scheme = scheme();
        graphics.setColor(scheme.background());
        graphics.fillRect(0, 0, width, height);
        switch (style) {
            case DOTS -> GridPainter.paintDots(graphics, viewport, width, height, scheme);
            case LINES -> GridPainter.paintLines(graphics, viewport, width, height, lineSpacing, scheme);
            case NONE -> {
            }
        }
    }

    /** Today's grid: a dot on every unit (every fourth one when they would be too close). */
    public void paintGridDots(Graphics2D graphics, Viewport viewport, int width, int height) {
        GridPainter.paintDots(graphics, viewport, width, height, scheme());
    }

    /**
     * Paints the frame under {@code state.policy()}: in black and white with {@link MonochromeScheme} and through
     * {@link MonochromeGraphics}, so no colour gets through.
     */
    public void paint(Graphics2D graphics, RenderState state) {
        if (state.policy().monochrome()) {
            paintScene(new MonochromeGraphics(graphics), state, MonochromeScheme.of(scheme()));
        } else {
            paintScene(graphics, state, scheme());
        }
    }

    private void paintScene(Graphics2D graphics, RenderState state, ColorScheme scheme) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        ShortCircuitHighlight highlight = highlights.shortCircuits(state);
        WidthMismatchHighlight mismatches = highlights.widthMismatches(state);

        // What the graphics can show, in document pixels: a piece outside it is skipped (null: paint everything).
        Rectangle2D area = graphics.getClipBounds();
        paintFrames(graphics, state, scheme);
        paintSelectedWireHalos(graphics, state, scheme);
        paintProblemGlow(graphics, state, scheme, highlight, mismatches);
        paintWires(graphics, state, scheme, highlight, mismatches, area);
        paintJunctions(graphics, state, scheme, area);
        paintComponents(graphics, state, scheme, highlight, area);

        paintComponentLabels(graphics, state, scheme, area);
        paintTextLabels(graphics, state, scheme, area);
        if (state.policy().paintBusValues()) {
            paintBusValues(graphics, state, scheme, area);
        }
        paintDriverPinHalos(graphics, scheme, highlight);
        paintPinWidths(graphics, mismatches, scheme);
        paintOpenPins(graphics, state, scheme, area);
        paintStickyNotes(graphics, state, scheme, area);
    }

    /** True when {@code bounds} (grid units) grown by {@code margin} units touches {@code area}, or there is none. */
    private static boolean shows(Rectangle2D area, Bounds bounds, double margin) {
        return area == null || area.intersects((bounds.x() - margin) * UNIT, (bounds.y() - margin) * UNIT,
                (bounds.width() + 2 * margin) * UNIT, (bounds.height() + 2 * margin) * UNIT);
    }

    /** True when a mark of up to one unit around {@code point} touches {@code area}, or there is none. */
    private static boolean shows(Rectangle2D area, GridPoint point) {
        return area == null || area.intersects(point.x() * UNIT - UNIT, point.y() * UNIT - UNIT, 2 * UNIT, 2 * UNIT);
    }

    /** True when {@code box} (document pixels) with its outline gap touches {@code area}, or there is none. */
    private static boolean shows(Rectangle2D area, Rectangle2D box) {
        double gap = OUTLINE_GAP + UNIT;
        return area == null || area.intersects(box.getX() - gap, box.getY() - gap, box.getWidth() + 2 * gap,
                box.getHeight() + 2 * gap);
    }

    /** The user's sticky notes, the last pass: paper on top of everything, in document order. */
    private void paintStickyNotes(Graphics2D graphics, RenderState state, ColorScheme scheme, Rectangle2D area) {
        if (!state.policy().paintStickyNotes()) {
            return;
        }
        // logical pixels, like the hit tester's: the device (HiDPI) scale is not part of the zoom the user sees
        double pixelsPerGrid = UNIT * graphics.getTransform().getScaleX() / PainterSupport.screenScale(graphics);
        for (StickyNote note : state.document().stickyNotes()) {
            if (!shows(area, StickyNoteLayout.paperOf(note))) {
                continue;
            }
            StickyNotePainter.paint(graphics, note, scheme, pixelsPerGrid, state.policy());
            if (state.selection().contains(note.id())) {
                paintSelectionOutline(graphics, StickyNoteLayout.paperOf(note), state, scheme);
            }
        }
    }

    /** Halo and marching ants under each selected, visible wire. */
    private void paintSelectedWireHalos(Graphics2D graphics, RenderState state, ColorScheme scheme) {
        for (Wire wire : state.document().wires()) {
            if (state.selection().contains(wire.id()) && !state.hiddenWires().contains(wire.id())) {
                Shape halo = SELECTED_WIRE.createStrokedShape(line(wire));
                graphics.setColor(PainterSupport.withAlpha(scheme.selection(), 90));
                graphics.fill(halo);
                MarchingAnts.draw(graphics, halo, scheme.selection(), SELECTION_OUTLINE_WIDTH,
                        state.selectionDashPhase());
            }
        }
    }

    /** The pulsing glow under wires with a short circuit or a width mismatch. */
    private void paintProblemGlow(Graphics2D graphics, RenderState state, ColorScheme scheme,
                                  ShortCircuitHighlight highlight, WidthMismatchHighlight mismatches) {
        if (state.paintsProblemGlow()) {
            // one path, so where problem wires meet the glow is not painted twice (and darker)
            Path2D.Double glow = new Path2D.Double();
            for (Wire wire : state.document().wires()) {
                if ((highlight.wires().contains(wire.id()) || mismatches.wires().contains(wire.id()))
                        && !state.hiddenWires().contains(wire.id())) {
                    glow.append(line(wire), false);
                }
            }
            graphics.setStroke(PROBLEM_GLOW);
            graphics.setColor(PainterSupport.withAlpha(scheme.wireConflict(),
                    ProblemPulse.alpha(state.problemPulsePhase())));
            graphics.draw(glow);
        }
    }

    /** The wires themselves, with a gap where one crosses another. */
    private void paintWires(Graphics2D graphics, RenderState state, ColorScheme scheme,
                            ShortCircuitHighlight highlight, WidthMismatchHighlight mismatches, Rectangle2D area) {
        // one net lookup and one stroke choice per wire. A gap's width depends on the stroke of each wire crossing it,
        // so when the document has crossings every look is worked out first and kept; without crossings (the common
        // circuit) nothing is kept and no map is made
        Map<ElementId, List<Crossing>> gaps = crossingCache.gapsByVerticalWire(state.document(), registry);
        Map<ElementId, WireLook> looks = gaps.isEmpty() ? Map.of() : new HashMap<>();
        if (!gaps.isEmpty()) {
            for (Wire wire : state.document().wires()) {
                looks.put(wire.id(), WireLook.of(wire, state, highlight, mismatches, scheme));
            }
        }
        for (Wire wire : state.document().wires()) {
            if (state.hiddenWires().contains(wire.id())
                    || !shows(area, Bounds.of(wire.start(), wire.end()), PIECE_MARGIN)) {
                continue;
            }
            WireLook look = gaps.isEmpty() ? WireLook.of(wire, state, highlight, mismatches, scheme)
                    : looks.get(wire.id());
            graphics.setStroke(look.stroke());
            graphics.setColor(look.color());
            List<Crossing> crossings = gaps.getOrDefault(wire.id(), List.of());
            if (crossings.isEmpty()) {
                graphics.draw(line(wire));
            } else {
                drawWithGaps(graphics, wire, crossings, looks, look.stroke());
            }
        }
    }

    /** The dots where wires join. */
    private void paintJunctions(Graphics2D graphics, RenderState state, ColorScheme scheme, Rectangle2D area) {
        Set<GridPoint> busPoints = highlights.busPoints(state.netlist());
        graphics.setColor(scheme.componentStroke());
        for (GridPoint junction : junctionCache.of(state.document())) {
            if (shows(area, junction)) {
                graphics.fill(circle(junction, busPoints.contains(junction) ? BUS_JUNCTION_RADIUS : JUNCTION_RADIUS));
            }
        }
    }

    /** Every component, with its conflict and selection outlines. */
    private void paintComponents(Graphics2D graphics, RenderState state, ColorScheme scheme,
                                 ShortCircuitHighlight highlight, Rectangle2D area) {
        Map<String, Integer> tunnelColors = Tunnels.colorsByName(state.document());
        // a memory's name sits in its title bar (RAM1, ROM1... per kind when it has no label)
        MemoryNames.Numbering memoryNames = new MemoryNames.Numbering();
        TerminalAnimation animation = terminalAnimation(state.policy());
        forgetTerminalsOutside(state.document());
        pixelScreens.forgetOutside(state.document());
        for (Component documentComponent : state.document().components()) {
            Component component = state.shown(documentComponent);
            ComponentType type = shownTypeOf(state, component);
            String memoryName = memoryNames.nameOf(component); // every memory counts, shown or not: RAM2 is always RAM2
            if (!shows(area, drawnAreaOf(state, component))) {
                continue;
            }
            if (painters.painterFor(type.id()) instanceof TunnelPainter tunnelPainter) {
                paintTunnel(graphics, state, scheme, component, tunnelPainter, tunnelColors);
            } else if (painters.painterFor(type.id()) instanceof MemoryPainter memoryPainter) {
                paintMemory(graphics, state, scheme, component, type, memoryPainter, memoryName);
            } else if (painters.painterFor(type.id()) instanceof TerminalPainter terminalPainter) {
                paintTerminal(graphics, state, scheme, component, type, terminalPainter, animation);
            } else if (painters.painterFor(type.id()) instanceof KeyboardPainter keyboardPainter) {
                paintKeyboard(graphics, state, scheme, component, type, keyboardPainter);
            } else if (painters.painterFor(type.id()) instanceof GamePadPainter gamePadPainter) {
                paintGamePad(graphics, state, scheme, component, type, gamePadPainter);
            } else if (painters.painterFor(type.id()) instanceof UartPainter uartPainter) {
                paintUart(graphics, state, scheme, component, type, uartPainter, animation);
            } else if (painters.painterFor(type.id()) instanceof PixelScreenPainter pixelScreenPainter) {
                paintPixelScreen(graphics, state, scheme, component, type, pixelScreenPainter);
            } else if (painters.painterFor(type.id()) instanceof LedMatrixPainter matrixPainter
                    && afterglowShown(component, state)) {
                paintMatrixWithAfterglow(graphics, state, scheme, component, type, matrixPainter);
            } else {
                terminalMotions.remove(component.id()); // a matrix whose afterglow was just turned off moves no more
                ComponentDrawing.paint(graphics, type, component,
                        state.snapshot().componentState(component.id().value()), scheme, painters);
            }
            paintOutlines(graphics, state, scheme, highlight, component, type);
        }
    }

    private void paintTunnel(Graphics2D graphics, RenderState state, ColorScheme scheme, Component component,
                             TunnelPainter tunnelPainter, Map<String, Integer> tunnelColors) {
        TunnelPainter.Look look = tunnelLook(component, state, tunnelColors, scheme);
        ComponentDrawing.paintPlaced(graphics, TunnelShape.placement(component),
                local -> tunnelPainter.paint(local, component, look, scheme));
    }

    private void paintMemory(Graphics2D graphics, RenderState state, ColorScheme scheme, Component component,
                             ComponentType type, MemoryPainter memoryPainter, String name) {
        VisibleState memoryState = state.snapshot().componentState(component.id().value());
        MemoryLights lights = memoryActivity.lights(component.id().value(), memoryState, state.snapshot().time());
        rememberLights(component.id(), lights, drawnAreaOf(state, component));
        Map<String, Object> parameters = withPieceContents(component, state);
        ComponentDrawing.paintPlaced(graphics, type, component, local -> memoryPainter.paintWithLabel(local,
                type, parameters, memoryState, scheme, name, lights));
    }

    private void rememberLights(ElementId memory, MemoryLights lights, Rectangle2D area) {
        if (lights.reading() || lights.writing()) {
            litMemories.put(memory, new PassingLook(area, lights));
        } else {
            litMemories.remove(memory);
        }
    }

    /** A pixel screen from the picture this view keeps of it; an export and a printed page keep none. */
    private void paintPixelScreen(Graphics2D graphics, RenderState state, ColorScheme scheme, Component component,
                                  ComponentType type, PixelScreenPainter painter) {
        VisibleState screenState = state.snapshot().componentState(component.id().value());
        if (!state.policy().animateParts() || !(screenState instanceof VisibleState.PixelScreenState screen)) {
            ComponentDrawing.paint(graphics, type, component, screenState, scheme, painters);
            return;
        }
        PixelScreenRaster raster = painter.rasterOf(screen.owner());
        pixelScreens.keep(component.id(), raster);
        ComponentDrawing.paintPlaced(graphics, type, component, local -> painter.paintLive(local, type,
                component.parameters(), screenState, scheme, raster));
    }

    private void paintKeyboard(Graphics2D graphics, RenderState state, ColorScheme scheme, Component component,
                               ComponentType type, KeyboardPainter keyboardPainter) {
        VisibleState keyboardState = state.snapshot().componentState(component.id().value());
        boolean capturing = state.capturingPart().filter(component.id()::equals).isPresent();
        String label = component.label().isBlank() ? null : component.label();
        ComponentDrawing.paintPlaced(graphics, type, component, local -> keyboardPainter.paintWithCapture(local,
                type, component.parameters(), keyboardState, scheme, label, capturing));
    }

    private void paintGamePad(Graphics2D graphics, RenderState state, ColorScheme scheme, Component component,
                              ComponentType type, GamePadPainter gamePadPainter) {
        VisibleState held = state.snapshot().componentState(component.id().value());
        boolean playing = state.capturingPart().filter(component.id()::equals).isPresent();
        ComponentPainter painter = playing ? gamePadPainter::paintPlaying : gamePadPainter;
        ComponentDrawing.paintPlaced(graphics, type, component, local -> painter.paint(local, type,
                component.parameters(), held, scheme));
    }

    /** The red outline of a part in a short circuit and the marching ants of a selected one. */
    private void paintOutlines(Graphics2D graphics, RenderState state, ColorScheme scheme,
                               ShortCircuitHighlight highlight, Component component, ComponentType type) {
        if (highlight.components().contains(component.id())) {
            graphics.setStroke(CONFLICT_OUTLINE);
            graphics.setColor(scheme.wireConflict());
            graphics.draw(outline(type, component));
        }
        if (state.selection().contains(component.id())) {
            MarchingAnts.draw(graphics, outline(type, component), scheme.selection(), SELECTION_OUTLINE_WIDTH,
                    state.selectionDashPhase());
        }
    }

    /**
     * Whether {@code component} is a Matriz LED that fades on this paint: never in an export or a printed page, and
     * not with «Animaciones: No» or an inactive window (the motion gate), where a LED goes off at once.
     */
    private boolean afterglowShown(Component component, RenderState state) {
        return state.policy().animateParts() && motionGate.getAsBoolean()
                && Boolean.TRUE.equals(component.parameters().get(LedMatrixTypes.AFTERGLOW))
                && state.snapshot().componentState(component.id().value()) instanceof VisibleState.LedMatrixState;
    }

    /**
     * A Matriz LED with its afterglow; while a LED of it fades, it is one of the moving parts the canvas's animation
     * clock repaints, due at once, so it fades to fully off even when the simulation stops changing it.
     */
    private void paintMatrixWithAfterglow(Graphics2D graphics, RenderState state, ColorScheme scheme,
                                          Component component, ComponentType type, LedMatrixPainter painter) {
        VisibleState.LedMatrixState matrixState = (VisibleState.LedMatrixState) state.snapshot()
                .componentState(component.id().value());
        double[][] levels = ledMatrixGlow.levels(component.id().value(), matrixState);
        ComponentDrawing.paintPlaced(graphics, type, component, local -> painter.paintWithLevels(local, type,
                component.parameters(), matrixState, scheme, levels));
        if (LedMatrixGlow.fading(levels)) {
            terminalMotions.put(component.id(), new TerminalMotion(outline(type, component), terminalActivity.now()));
        } else {
            terminalMotions.remove(component.id());
        }
    }

    private TerminalAnimation terminalAnimation(PaintPolicy policy) {
        if (!policy.animateParts()) {
            return TerminalAnimation.EXPORT;
        }
        return motionGate.getAsBoolean() ? TerminalAnimation.LIVE : TerminalAnimation.STILL;
    }

    private void forgetTerminalsOutside(CircuitDocument document) {
        if (!terminalMotions.isEmpty()) {
            terminalMotions.keySet().removeIf(id -> document.component(id).isEmpty());
        }
        litMemories.keySet().removeIf(id -> document.component(id).isEmpty());
        if (!terminalScreens.isEmpty()) {
            terminalScreens.keySet().removeIf(id -> document.component(id).isEmpty());
        }
    }

    /**
     * The picture this view keeps of {@code component}'s screen; past {@link #MAXIMUM_TERMINAL_SCREENS} the others
     * are forgotten.
     */
    private TerminalScreenRaster terminalScreen(ElementId component) {
        TerminalScreenRaster raster = terminalScreens.get(component);
        if (raster == null) {
            if (terminalScreens.size() >= MAXIMUM_TERMINAL_SCREENS) {
                terminalScreens.clear();
            }
            raster = new TerminalScreenRaster();
            terminalScreens.put(component, raster);
        }
        return raster;
    }

    /** A part with an animated screen (a Terminal, a UART): its state, its moment of the animation and its label. */
    private record ScreenPart(VisibleState state, TerminalMoment moment, Optional<String> label) { }

    private ScreenPart screenPart(RenderState state, Component component, ComponentType type,
                                  TerminalAnimation animation) {
        VisibleState partState = state.snapshot().componentState(component.id().value());
        TerminalLook look = TerminalLook.of(type.resolveParameters(component.parameters()));
        TerminalMoment moment = terminalActivity.moment(component.id().value(), partState, look, animation);
        Optional<String> label = component.label().isBlank() ? Optional.empty() : Optional.of(component.label());
        return new ScreenPart(partState, moment, label);
    }

    /**
     * A Terminal at this view's moment of its animation, with its label in the title bar; remembers what of it moves
     * so the canvas's clock repaints just that.
     */
    private void paintTerminal(Graphics2D graphics, RenderState state, ColorScheme scheme, Component component,
                               ComponentType type, TerminalPainter painter, TerminalAnimation animation) {
        ScreenPart part = screenPart(state, component, type, animation);
        AffineTransform documentToDevice = graphics.getTransform();
        ComponentDrawing.paintPlaced(graphics, type, component,
                local -> paintTerminalPlaced(local, component, type, painter, animation, part, scheme,
                        documentToDevice));
    }

    private void paintTerminalPlaced(Graphics2D local, Component component, ComponentType type,
                                     TerminalPainter painter, TerminalAnimation animation, ScreenPart part,
                                     ColorScheme scheme, AffineTransform documentToDevice) {
        VisibleState terminalState = part.state();
        TerminalMoment moment = part.moment();
        Optional<String> label = part.label();
        if (animation == TerminalAnimation.EXPORT) {
            painter.paintLive(local, type, component.parameters(), terminalState, scheme, label, moment);
        } else {
            painter.paintLive(local, type, component.parameters(), terminalState, scheme, label, moment,
                    terminalScreen(component.id()));
        }
        rememberMotion(component.id(), painter.movingArea(type, component.parameters(), terminalState, moment),
                local, documentToDevice, moment);
    }

    /**
     * A UART 16550 with its label and the capture look, its integrated screen animated like a Terminal's; remembers
     * what of it moves so the canvas's clock repaints just that. A UART with TX and RX pins has no screen to animate
     * and keeps no picture.
     */
    private void paintUart(Graphics2D graphics, RenderState state, ColorScheme scheme, Component component,
                           ComponentType type, UartPainter painter, TerminalAnimation animation) {
        ScreenPart part = screenPart(state, component, type, animation);
        boolean capturing = state.capturingPart().filter(component.id()::equals).isPresent();
        boolean animated = animation != TerminalAnimation.EXPORT
                && VisibleState.terminalScreen(part.state()).isPresent();
        UartDrawing drawing = new UartDrawing(part, new UartPainter.Look(part.label(), capturing), animated);
        AffineTransform documentToDevice = graphics.getTransform();
        ComponentDrawing.paintPlaced(graphics, type, component, local -> paintUartPlaced(local, component, type,
                painter, scheme, drawing, documentToDevice));
    }

    /** How one UART is drawn this paint: its screen part, its capture look and whether its screen is animated. */
    private record UartDrawing(ScreenPart part, UartPainter.Look look, boolean animated) { }

    private void paintUartPlaced(Graphics2D local, Component component, ComponentType type, UartPainter painter,
                                 ColorScheme scheme, UartDrawing drawing, AffineTransform documentToDevice) {
        VisibleState uartState = drawing.part().state();
        TerminalMoment moment = drawing.part().moment();
        if (drawing.animated()) {
            painter.paintLive(local, type, component.parameters(), uartState, scheme, drawing.look(), moment,
                    terminalScreen(component.id()));
        } else {
            painter.paintWithCapture(local, type, component.parameters(), uartState, scheme,
                    drawing.part().label(), drawing.look().capturing());
            terminalScreens.remove(component.id());
        }
        rememberMotion(component.id(), painter.movingArea(type, component.parameters(), uartState, moment),
                local, documentToDevice, moment);
    }

    /** Remembers {@code component}'s {@code moving} area, drawn with {@code local}, or that nothing of it moves. */
    private void rememberMotion(ElementId component, Optional<Rectangle2D> moving, Graphics2D local,
                                AffineTransform documentToDevice, TerminalMoment moment) {
        if (moving.isPresent()) {
            terminalMotions.put(component, new TerminalMotion(documentArea(moving.get(), local.getTransform(),
                    documentToDevice), moment.nextChangeNanos()));
        } else {
            terminalMotions.remove(component);
        }
    }

    /** {@code localArea} of a part drawn with {@code localToDevice}, in document pixels. */
    private static Rectangle2D documentArea(Rectangle2D localArea, AffineTransform localToDevice,
                                            AffineTransform documentToDevice) {
        try {
            AffineTransform localToDocument = documentToDevice.createInverse();
            localToDocument.concatenate(localToDevice);
            return localToDocument.createTransformedShape(localArea).getBounds2D();
        } catch (NoninvertibleTransformException exception) {
            throw new IllegalStateException("a paint with a degenerate transform", exception);
        }
    }

    /** A halo on each pin driving a conflicted net. */
    private void paintDriverPinHalos(Graphics2D graphics, ColorScheme scheme, ShortCircuitHighlight highlight) {
        for (GridPoint pin : highlight.driverPins()) {
            graphics.setColor(PainterSupport.withAlpha(scheme.wireConflict(), 90));
            graphics.fill(circle(pin, HALO_RADIUS));
            graphics.setStroke(WIRE);
            graphics.setColor(scheme.wireConflict());
            graphics.draw(circle(pin, HALO_RADIUS));
        }
    }

    /**
     * How a tunnel looks this frame: a salida takes its entrada's colour (grey without one), and the stub is drawn
     * like the wire it joins, in its net's state colour and thick when that net is a bus. The tunnel's pin has no
     * width of its own, so the width is the net's. In black and white every tunnel is the same dark grey and the
     * stub takes its wire's grey.
     */
    private TunnelPainter.Look tunnelLook(Component tunnel, RenderState state, Map<String, Integer> tunnelColors,
                                          ColorScheme scheme) {
        Optional<Net> net = state.netlist().netForPin(new PinRef(tunnel.id(), 0));
        boolean bus = net.map(found -> found.width() > 1).orElse(false);
        if (state.policy().monochrome()) {
            return new TunnelPainter.Look(MonochromeScheme.TUNNEL, MonochromeScheme.monochromeLook(
                    WireState.of(net, state.snapshot(), state.netlistToken()), bus).color(), bus);
        }
        return new TunnelPainter.Look(scheme.tunnelColor(TunnelPainter.colorIndex(tunnel, tunnelColors)),
                SignalColors.wireColor(net, state.snapshot(), state.netlistToken(), scheme), bus);
    }

    /** Frames under everything else, the larger first so a nested frame's tint shows over its parent's. */
    private void paintFrames(Graphics2D graphics, RenderState state, ColorScheme scheme) {
        List<Frame> frames = state.document().frames();
        if (frames.isEmpty()) {
            return;
        }
        double pixelsPerGrid = UNIT * graphics.getTransform().getScaleX();
        for (Frame frame : frames.stream()
                .sorted(Comparator.comparingLong((Frame candidate) -> (long) candidate.width() * candidate.height())
                        .reversed())
                .toList()) {
            FramePainter.paint(graphics, frame, scheme, pixelsPerGrid, state.policy());
            if (state.selection().contains(frame.id())) {
                paintSelectionOutline(graphics, FramePainter.bounds(frame), state, scheme);
            }
        }
    }

    /**
     * How one wire is drawn this frame: its stroke and colour, from its net (looked up once per wire per frame) and
     * whether it is a problem wire (short circuit or width mismatch, in the conflict color). In black and white the
     * state is told by grey level and dash pattern ({@link MonochromeScheme#monochromeLook}); a mismatched wire keeps
     * its own dashes, in black. The stroke is never thinner than the policy's minimum.
     */
    private record WireLook(BasicStroke stroke, Color color) {

        static WireLook of(Wire wire, RenderState state, ShortCircuitHighlight highlight,
                           WidthMismatchHighlight mismatches, ColorScheme scheme) {
            PaintPolicy policy = state.policy();
            Optional<Net> net = state.netlist().netForWire(wire.id());
            boolean bus = net.map(found -> found.width() > 1).orElse(false);
            if (policy.monochrome()) {
                MonochromeScheme.WireLook look;
                if (highlight.wires().contains(wire.id())) {
                    look = MonochromeScheme.monochromeLook(WireState.CONFLICT, bus);
                } else if (mismatches.wires().contains(wire.id())) {
                    look = new MonochromeScheme.WireLook(MonochromeScheme.BLACK, MISMATCH_WIRE);
                } else {
                    look = MonochromeScheme.monochromeLook(
                            WireState.of(net, state.snapshot(), state.netlistToken()), bus);
                }
                return new WireLook(policy.widened(look.stroke()), look.color());
            }
            if (highlight.wires().contains(wire.id())) {
                return new WireLook(policy.widened(CONFLICT_WIRE), scheme.wireConflict());
            }
            if (mismatches.wires().contains(wire.id())) {
                return new WireLook(policy.widened(MISMATCH_WIRE), scheme.wireConflict());
            }
            return new WireLook(policy.widened(bus ? BUS_WIRE : WIRE),
                    SignalColors.wireColor(net, state.snapshot(), state.netlistToken(), scheme));
        }
    }

    /**
     * How far {@code stroke} paints past the end of a line: half its width for round (and square) caps, nothing for
     * a butt cap (the dashed mismatch stroke).
     */
    private static double capReach(BasicStroke stroke) {
        return stroke.getEndCap() == BasicStroke.CAP_BUTT ? 0 : stroke.getLineWidth() / 2;
    }

    /**
     * A vertical wire that other wires cross, drawn as the spans between the gaps ({@link WireGaps}), so it reads as
     * passing under them. The gap allows for the vertical stroke's own cap ({@link #capReach}), so a round-capped and
     * a butt-capped stroke both stop {@link WireGaps#CLEARANCE} pixels from the horizontal stroke. A dashed stroke
     * restarts its pattern on each span.
     */
    private static void drawWithGaps(Graphics2D graphics, Wire wire, List<Crossing> crossings,
                                     Map<ElementId, WireLook> looks, BasicStroke stroke) {
        List<WireGaps.Cut> cuts = crossings.stream()
                .map(crossing -> new WireGaps.Cut(crossing.point().y() * UNIT,
                        lineWidth(looks.get(crossing.horizontalWire()))))
                .toList();
        double x = wire.start().x() * UNIT;
        for (WireGaps.Span span : WireGaps.visibleSpans(wire.start().y() * UNIT, wire.end().y() * UNIT, cuts,
                capReach(stroke))) {
            graphics.draw(new Line2D.Double(x, span.from(), x, span.to()));
        }
    }

    private static double lineWidth(WireLook look) {
        return (look == null ? WIRE : look.stroke()).getLineWidth();
    }

    /**
     * An empty socket (a hollow mark, a little bigger than the pin dot) on each pin that nothing else touches (no
     * wire, no other pin): every input pin of any component (M6.1-E: a loose input stays Z, and this shows it) and
     * every pin of a bus splitter or joiner, so a bit left unwired is noticed. Outputs of other components keep their
     * dot. Only with a netlist that matches the document.
     */
    private void paintOpenPins(Graphics2D graphics, RenderState state, ColorScheme scheme, Rectangle2D area) {
        if (state.netlistToken() != state.document().structureRevision()) {
            return;
        }
        graphics.setStroke(OPEN_PIN_RING);
        for (Component documentComponent : state.document().components()) {
            Component component = state.shown(documentComponent);
            ComponentType type = shownTypeOf(state, component);
            if (!shows(area, drawnAreaOf(state, component))) {
                continue;
            }
            boolean busPart = StandardComponentTypes.BUS_SPLITTER.equals(component.typeId())
                    || StandardComponentTypes.BUS_JOINER.equals(component.typeId());
            for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
                if (!busPart && !type.pin(pinIndex).isInput()) {
                    continue;
                }
                Optional<Net> net = state.netlist().netForPin(new PinRef(component.id(), pinIndex));
                boolean open = connectionPoints.isOpen(state.document(), component, pinIndex, net);
                if (!open) {
                    continue;
                }
                GridPoint location = type.pinLocation(component, pinIndex);
                Shape mark = type.pin(pinIndex).width() > 1
                        ? new Rectangle2D.Double(location.x() * UNIT - OPEN_BUS_PIN_HALF_SIDE,
                        location.y() * UNIT - OPEN_BUS_PIN_HALF_SIDE, 2 * OPEN_BUS_PIN_HALF_SIDE,
                        2 * OPEN_BUS_PIN_HALF_SIDE)
                        : circle(location, OPEN_PIN_RADIUS);
                graphics.setColor(scheme.background());
                graphics.fill(mark);
                graphics.setColor(scheme.componentStroke());
                graphics.draw(mark);
            }
        }
    }

    /** The widths of the pins of mismatched nets ("1", "8", or "1/8" for pins touching at one point). */
    private void paintPinWidths(Graphics2D graphics, WidthMismatchHighlight mismatches, ColorScheme scheme) {
        graphics.setFont(TextFonts.tagFont());
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        FontMetrics metrics = graphics.getFontMetrics();
        for (Map.Entry<GridPoint, List<Integer>> entry : mismatches.pinWidths().entrySet()) {
            String text = entry.getValue().stream().map(String::valueOf).collect(Collectors.joining("/"));
            double left = entry.getKey().x() * UNIT + PIN_WIDTH_OFFSET;
            double baseline = entry.getKey().y() * UNIT - PIN_WIDTH_OFFSET;
            paintTag(graphics, metrics, text, left, baseline, scheme.wireConflict(), scheme);
        }
    }

    /** The registry this renderer resolves the circuit's components with. */
    public ComponentTypeRegistry registry() {
        return registry;
    }

    /** A ghost drawn without its circuit: a salida in palette colour 0 (see the four-argument overload). */
    public void paintGhost(Graphics2D graphics, DocumentElement element) {
        paintGhost(graphics, element, registry);
    }

    /** Like {@link #paintGhost(Graphics2D, DocumentElement, ComponentTypeRegistry, Map)} without tunnel colours. */
    public void paintGhost(Graphics2D graphics, DocumentElement element, ComponentTypeRegistry types) {
        paintGhost(graphics, element, types, Map.of());
    }

    /**
     * A semi-transparent preview; {@code types} resolves components (a pasted fragment brings its own definitions).
     * A salida's tag takes the colour of its name in {@code tunnelColors} (palette colour 0 for a name without one),
     * so the ghost shows the colour it will have once placed; the caller, who knows the target circuit, resolves them
     * ({@link Tunnels#colorsByName}). An entrada keeps its own colour.
     */
    public void paintGhost(Graphics2D graphics, DocumentElement element, ComponentTypeRegistry types,
                           Map<String, Integer> tunnelColors) {
        ColorScheme scheme = scheme();
        Composite previous = graphics.getComposite();
        graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.5f));
        try {
            switch (element) {
                case Component component when painters.painterFor(component.typeId())
                        instanceof TunnelPainter tunnelPainter ->
                        paintTunnelGhost(graphics, component, tunnelPainter, tunnelColors, scheme);
                case Component component -> ComponentDrawing.paint(graphics, types.typeOf(component),
                        component, VisibleState.NONE, scheme, painters);
                case Wire wire -> {
                    graphics.setStroke(WIRE);
                    graphics.setColor(scheme.preview());
                    graphics.draw(line(wire));
                }
                case TextLabel label -> paintNoteGhost(graphics, label, scheme);
                case Frame frame -> FramePainter.paint(graphics, frame, scheme, Double.MAX_VALUE);
                case StickyNote note -> StickyNotePainter.paintGhost(graphics, note, scheme.preview());
            }
        } finally {
            graphics.setComposite(previous);
        }
    }

    private static void paintTunnelGhost(Graphics2D graphics, Component tunnel, TunnelPainter tunnelPainter,
                                         Map<String, Integer> tunnelColors, ColorScheme scheme) {
        int colorIndex = TunnelPainter.colorIndex(tunnel, tunnelColors);
        TunnelPainter.Look look = new TunnelPainter.Look(
                scheme.tunnelColor(colorIndex == Tunnels.NO_COLOR ? 0 : colorIndex), scheme.componentStroke(), false);
        ComponentDrawing.paintPlaced(graphics, TunnelShape.placement(tunnel),
                local -> tunnelPainter.paint(local, tunnel, look, scheme));
    }

    private void paintComponentLabels(Graphics2D graphics, RenderState state, ColorScheme scheme,
                                      Rectangle2D area) {
        graphics.setFont(LabelLayout.font());
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setColor(scheme.text());
        for (Component documentComponent : state.document().components()) {
            Component component = state.shown(documentComponent);
            ComponentType type = shownTypeOf(state, component);
            if (!shows(area, type.bounds(component), LABEL_MARGIN)) {
                continue;
            }
            LabelLayout.componentLabel(type, component)
                    .ifPresent(placed -> FallbackText.draw(graphics, placed.text(), placed.baselineX(),
                            placed.baselineY()));
        }
    }

    /**
     * The memory's parameters with the contents the frame shows for it: in a component tab, those of the piece of
     * «Valores de» when it starts from other contents than the component's (its «no cabe» warning and its content
     * window without live values follow them).
     */
    private static Map<String, Object> withPieceContents(Component memory, RenderState state) {
        String contents = state.pieceContents().get(memory.id());
        if (contents == null) {
            return memory.parameters();
        }
        Map<String, Object> parameters = new HashMap<>(memory.parameters());
        parameters.put(MemoryTypes.CONTENTS, contents);
        return parameters;
    }

    /** The type of {@code component} as {@code state} shows it: a previewed part's own, else the cached one. */
    ComponentType shownTypeOf(RenderState state, Component component) {
        return state.previewedParts().containsKey(component.id()) ? registry.typeOf(component)
                : placedTypes.typeOf(state.document(), component, registry);
    }

    /** Where {@code component}, as {@code state} shows it, is drawn: {@link SelectionArea}, in document pixels. */
    Rectangle2D drawnAreaOf(RenderState state, Component component) {
        return state.previewedParts().containsKey(component.id())
                ? SelectionArea.of(registry.typeOf(component), component)
                : placedTypes.areaOf(state.document(), component, registry);
    }

    /**
     * The resolved type and the drawn area of each component of a document, kept while its revision lasts: resolving
     * one specializes the registered type with the component's parameters, too much to repeat for every piece on every
     * frame of a big flat circuit. Any change to the document (a click included) starts over, so nothing stale is kept.
     */
    private static final class PlacedTypes {

        private CircuitDocument document;
        private long revision;
        private final Map<ElementId, ComponentType> types = new HashMap<>();
        private final Map<ElementId, Rectangle2D> areas = new HashMap<>();

        ComponentType typeOf(CircuitDocument owner, Component component, ComponentTypeRegistry registry) {
            if (owner != document || owner.revision() != revision) {
                types.clear();
                areas.clear();
                document = owner;
                revision = owner.revision();
            }
            ComponentType type = types.get(component.id());
            if (type == null) {
                type = registry.typeOf(component);
                types.put(component.id(), type);
            }
            return type;
        }

        Rectangle2D areaOf(CircuitDocument owner, Component component, ComponentTypeRegistry registry) {
            ComponentType type = typeOf(owner, component, registry); // starts over for another revision
            return areas.computeIfAbsent(component.id(), id -> SelectionArea.of(type, component));
        }
    }


    /** Each bus's value in hex, above its longest wire (beside it when vertical), on a backdrop of the board color. */
    private void paintBusValues(Graphics2D graphics, RenderState state, ColorScheme scheme, Rectangle2D area) {
        graphics.setFont(TextFonts.tagFont());
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        FontMetrics metrics = graphics.getFontMetrics();
        for (BusTags.Tag tag : busTags(state, metrics)) {
            if (shows(area, tag.box())) {
                paintTag(graphics, metrics, tag.text(), tag.left(), tag.baseline(), scheme.text(), scheme);
            }
        }
    }

    /** Where {@code state} writes the value of each bus with {@code metrics}, in the order of the buses. */
    private List<BusTags.Tag> busTags(RenderState state, FontMetrics metrics) {
        return busTags.of(state, highlights.busLabels(state), metrics, () -> state.document().components().stream()
                .map(component -> ComponentDrawing.documentBounds(shownTypeOf(state, component), component)).toList());
    }

    /**
     * What {@link #paint} writes over the buses of {@code state} in a paint with {@code documentToDevice}: nothing with
     * «Valores de los buses» off.
     */
    List<BusTags.Tag> busTags(RenderState state, AffineTransform documentToDevice) {
        if (!state.policy().paintBusValues()) {
            return List.of();
        }
        Graphics2D scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        try {
            scratch.transform(documentToDevice);
            scratch.setFont(TextFonts.tagFont());
            scratch.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            return busTags(state, scratch.getFontMetrics());
        } finally {
            scratch.dispose();
        }
    }

    /** Text on a translucent backdrop of the board color, so it stays legible over wires. */
    private static void paintTag(Graphics2D graphics, FontMetrics metrics, String text, double left,
                                 double baseline, Color color, ColorScheme scheme) {
        PainterSupport.paintTag(graphics, metrics, text, left, baseline, color, scheme.background());
    }

    private void paintTextLabels(Graphics2D graphics, RenderState state, ColorScheme scheme, Rectangle2D area) {
        for (TextLabel label : state.document().labels()) {
            if (!shows(area, LabelLayout.noteBox(label))) {
                continue;
            }
            NotePainter.paint(graphics, label, scheme, state.policy());
            if (state.selection().contains(label.id())) {
                paintSelectionOutline(graphics, LabelLayout.noteBox(label), state, scheme);
            }
        }
    }

    /**
     * The ghost of a note, in the preview colour like every other ghost: its lines and, when it has a box, the box's
     * outline (no fill, so what lies under the drop point shows through; review M4).
     */
    private static void paintNoteGhost(Graphics2D graphics, TextLabel label, ColorScheme scheme) {
        if (label.style().boxed()) {
            NotePainter.paintOutline(graphics, label, scheme.preview());
        }
        NotePainter.paintLines(graphics, label, scheme.preview());
    }

    private Rectangle2D outline(ComponentType type, Component component) {
        return withOutlineGap(SelectionArea.of(type, component));
    }

    /** {@code bounds} grown by the gap the selection outline keeps around what it marks. */
    private static Rectangle2D withOutlineGap(Rectangle2D bounds) {
        return new Rectangle2D.Double(bounds.getX() - OUTLINE_GAP, bounds.getY() - OUTLINE_GAP,
                bounds.getWidth() + 2 * OUTLINE_GAP, bounds.getHeight() + 2 * OUTLINE_GAP);
    }

    /** The marching ants around a selected note, frame or text, {@link #OUTLINE_GAP} outside its {@code bounds}. */
    private static void paintSelectionOutline(Graphics2D graphics, Rectangle2D bounds, RenderState state,
                                              ColorScheme scheme) {
        MarchingAnts.draw(graphics, withOutlineGap(bounds), scheme.selection(), SELECTION_OUTLINE_WIDTH,
                state.selectionDashPhase());
    }

    private static Line2D line(Wire wire) {
        return WireStrokes.line(wire);
    }

    private static Ellipse2D circle(GridPoint center, double radius) {
        return new Ellipse2D.Double(center.x() * UNIT - radius, center.y() * UNIT - radius, 2 * radius, 2 * radius);
    }
}
