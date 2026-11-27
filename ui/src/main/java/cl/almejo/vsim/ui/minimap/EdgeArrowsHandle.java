package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.canvas.edges.EdgeGesture;
import cl.almejo.vsim.ui.canvas.edges.EdgeGestures;
import cl.almejo.vsim.ui.canvas.edges.EdgeHandle;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.theme.ThemeColors;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import com.formdev.flatlaf.util.UIScale;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The edge arrows (minimapa spec §1, §3): while the circuit does not fit in the pane, a small arrow at each side and
 * corner behind which there are parts, placed along that edge at the span of those parts. A click travels to the
 * nearest of them; an arrow takes only presses on itself, so a drag that reaches the edge still autoscrolls. They sit
 * inset from the edge (clear of the rulers and of the presentation's edge bars) and slide along their edge past the
 * map or its button. The answer of {@link OffView} is kept until the view, the content or the problems change, so a
 * repaint does not walk the circuit again. EDT only.
 */
public final class EdgeArrowsHandle implements EdgeHandle {

    /**
     * Above the rulers (20) and the guides, so an arrow wins where it overlaps one, and below the ruler corner (30)
     * and the map (35), which an arrow slides past anyway.
     */
    private static final int PRIORITY = 25;
    /** Side of an arrow, in logical pixels at 100 % interface size: big enough to aim at without covering the circuit. */
    private static final int ARROW_SIZE = 24;
    /** Distance from the pane's edge: clear of the rulers (their size) and of the presentation's edge bars. */
    private static final int EDGE_INSET = 14;
    /** The room an arrow that slides past the map leaves around it. */
    private static final int GAP_AROUND_MAP = 4;
    /** The triangle's half-length as a share of the arrow's side: clear of the border, still readable. */
    private static final double GLYPH_SHARE = 0.28;
    /** Error red when the theme has no {@code Component.error.focusedBorderColor} (the Karnaugh wizard's red too). */
    private static final Color FALLBACK_PROBLEM_INK = new Color(0xE53935);
    /* An arrow lets a little of the circuit show through, less while the pointer is on it. */
    private static final float HOVERED_OPACITY = 0.95f;
    private static final float RESTING_OPACITY = 0.8f;
    private static final float BORDER_WIDTH = 1.5f;

    private final MapHost host;
    private final BooleanSupplier enabled;
    private final Supplier<Rectangle> mapArea;
    /* What cachedGroups were computed from; the revision starts where no content is. */
    private long cachedRevision = -1;
    private Rectangle2D cachedView = new Rectangle2D.Double();
    private List<MapProblem> cachedProblems = List.of();
    private List<OffViewGroup> cachedGroups = List.of();
    /* The arrow under the pointer, noted from the hover the controller reports; none while it is elsewhere. */
    private Optional<Direction> hoveredArrow = Optional.empty();

    /**
     * @param host    the canvas the arrows live on
     * @param enabled whether the Ver ▸ Mostrar ▸ «Minimapa» switch is on, read at each use
     * @param mapArea where the map (or its collapsed button) is in the pane right now, empty when there is none: the
     *                arrows slide past it
     */
    public EdgeArrowsHandle(MapHost host, BooleanSupplier enabled, Supplier<Rectangle> mapArea) {
        this.host = Objects.requireNonNull(host, "host");
        this.enabled = Objects.requireNonNull(enabled, "enabled");
        this.mapArea = Objects.requireNonNull(mapArea, "mapArea");
    }

    /** The groups to draw: none while off, while the circuit fits and while it is empty. */
    private List<OffViewGroup> groups() {
        if (!enabled.getAsBoolean() || !HostView.circuitOverflows(host)) {
            return List.of();
        }
        Rectangle2D view = HostView.viewInGrid(host).orElseThrow();
        long revision = host.content().revision();
        List<MapProblem> problems = host.problems();
        if (!isCachedFor(revision, view, problems)) {
            cachedGroups = OffView.of(view, host.content(), problems);
            cachedRevision = revision;
            cachedView = view;
            cachedProblems = problems;
        }
        return cachedGroups;
    }

    /**
     * Whether {@link #cachedGroups} answer for this content, view and problems. The problems are compared by identity
     * on purpose: the host hands the same list while they do not change ({@code LocatedProblems}), so a repaint while
     * simulating costs no walk over a long list.
     */
    private boolean isCachedFor(long revision, Rectangle2D view, List<MapProblem> problems) {
        return revision == cachedRevision && view.equals(cachedView) && problems == cachedProblems;
    }

    /** Where each arrow is in a pane of {@code canvasSize}, in logical pixels; only the directions with parts. */
    Map<Direction, Rectangle> arrowAreas(Dimension canvasSize) {
        Map<Direction, Rectangle> areas = new EnumMap<>(Direction.class);
        int side = UIScale.scale(ARROW_SIZE);
        int inset = UIScale.scale(EDGE_INSET);
        Rectangle avoid = mapArea.get();
        for (OffViewGroup group : groups()) {
            Rectangle wanted = wantedArea(group, canvasSize, side, inset);
            areas.put(group.direction(), slidPast(wanted, group.direction(), avoid, canvasSize, inset));
        }
        return areas;
    }

    private Rectangle wantedArea(OffViewGroup group, Dimension canvasSize, int side, int inset) {
        Direction direction = group.direction();
        Viewport viewport = host.viewport();
        int x = canvasSize.width - inset - side;
        int y = canvasSize.height - inset - side;
        if (direction.horizontal() < 0) {
            x = inset;
        } else if (direction.horizontal() == 0) {
            double middle = (group.spanStart() + group.spanEnd()) / 2;
            x = Math.clamp(Math.round(viewport.gridToScreen(middle, 0).getX()) - side / 2, inset,
                    Math.max(inset, canvasSize.width - inset - side));
        }
        if (direction.vertical() < 0) {
            y = inset;
        } else if (direction.vertical() == 0) {
            double middle = (group.spanStart() + group.spanEnd()) / 2;
            y = Math.clamp(Math.round(viewport.gridToScreen(0, middle).getY()) - side / 2, inset,
                    Math.max(inset, canvasSize.height - inset - side));
        }
        return new Rectangle(x, y, side, side);
    }

    /** {@code wanted}, or the nearest place along its edge that is not under {@code avoid}. */
    private static Rectangle slidPast(Rectangle wanted, Direction direction, Rectangle avoid, Dimension canvasSize,
                                      int inset) {
        if (avoid.isEmpty() || !wanted.intersects(avoid)) {
            return wanted;
        }
        boolean alongY = direction.horizontal() != 0 && direction.vertical() == 0;
        int gap = UIScale.scale(GAP_AROUND_MAP);
        int low = inset;
        int high = (alongY ? canvasSize.height : canvasSize.width) - inset - (alongY ? wanted.height : wanted.width);
        int before = (alongY ? avoid.y - wanted.height : avoid.x - wanted.width) - gap;
        int after = (alongY ? avoid.y + avoid.height : avoid.x + avoid.width) + gap;
        int current = alongY ? wanted.y : wanted.x;
        int best = current;
        int bestDistance = Integer.MAX_VALUE;
        for (int candidate : new int[]{before, after}) {
            if (candidate >= low && candidate <= high && Math.abs(candidate - current) < bestDistance) {
                best = candidate;
                bestDistance = Math.abs(candidate - current);
            }
        }
        return alongY ? new Rectangle(wanted.x, best, wanted.width, wanted.height)
                : new Rectangle(best, wanted.y, wanted.width, wanted.height);
    }

    private Optional<Direction> arrowAt(Point2D screen, Dimension canvasSize) {
        return arrowAreas(canvasSize).entrySet().stream()
                .filter(entry -> entry.getValue().contains(screen)).map(Map.Entry::getKey).findFirst();
    }

    private Optional<OffViewGroup> groupOf(Direction direction) {
        return groups().stream().filter(group -> group.direction() == direction).findFirst();
    }

    /** Whether a problem lies toward {@code direction}, behind the arrow there. */
    boolean hasProblem(Direction direction) {
        return groupOf(direction).map(OffViewGroup::hasProblem).orElse(false);
    }

    @Override
    public Shape hitArea(Dimension canvasSize) {
        Area area = new Area();
        arrowAreas(canvasSize).values().forEach(rectangle -> area.add(new Area(rectangle)));
        return area;
    }

    /** Only over an arrow, and never while the tool places a piece or draws between clicks: the edge scrolls then. */
    @Override
    public boolean claims(CanvasMouseEvent event) {
        return !host.toolOwnsThePointer() && arrowAt(event.screenPosition(), host.size()).isPresent();
    }

    @Override
    public int priority() {
        return PRIORITY;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }

    @Override
    public String tooltip() {
        return "";
    }

    @Override
    public String tooltipAt(CanvasMouseEvent event) {
        return arrowAt(event.screenPosition(), host.size()).flatMap(this::groupOf).map(EdgeArrowsHandle::tooltipOf)
                .orElse("");
    }

    private static String tooltipOf(OffViewGroup group) {
        String direction = Messages.text(directionKey(group.direction()));
        if (group.count() == 0) {
            return Messages.format("minimap.arrow.problemsOnly", group.problemCount(), direction);
        }
        String text = Messages.format("minimap.arrow.parts", group.count(), direction);
        return group.hasProblem() ? text + Messages.format("minimap.arrow.problems", group.problemCount()) : text;
    }

    private static String directionKey(Direction direction) {
        return switch (direction) {
            case NORTH -> "minimap.direction.NORTH";
            case NORTH_EAST -> "minimap.direction.NORTH_EAST";
            case EAST -> "minimap.direction.EAST";
            case SOUTH_EAST -> "minimap.direction.SOUTH_EAST";
            case SOUTH -> "minimap.direction.SOUTH";
            case SOUTH_WEST -> "minimap.direction.SOUTH_WEST";
            case WEST -> "minimap.direction.WEST";
            case NORTH_WEST -> "minimap.direction.NORTH_WEST";
        };
    }

    @Override
    public boolean hoverMoved(CanvasMouseEvent event) {
        Optional<Direction> now = arrowAt(event.screenPosition(), host.size());
        boolean changed = !now.equals(hoveredArrow);
        hoveredArrow = now;
        return changed;
    }

    @Override
    public void hoverEnded() {
        hoveredArrow = Optional.empty();
    }

    @Override
    public boolean shownInCaptures() {
        return false;
    }

    /** A press on an arrow: released over the same arrow, it travels to the nearest part that way. */
    @Override
    public EdgeGesture press(CanvasMouseEvent event) {
        Optional<Direction> pressedOn = arrowAt(event.screenPosition(), host.size());
        Optional<OffViewGroup> group = pressedOn.flatMap(this::groupOf);
        if (group.isEmpty()) {
            return EdgeGestures.NONE;
        }
        return EdgeGestures.click(release -> arrowAt(release, host.size()).equals(pressedOn),
                () -> host.travelTo(group.get().nearest()));
    }

    @Override
    public void paint(Graphics2D screenGraphics, Dimension canvasSize, boolean hovered) {
        Map<Direction, Rectangle> areas = arrowAreas(canvasSize);
        if (areas.isEmpty()) {
            return;
        }
        Graphics2D graphics = (Graphics2D) screenGraphics.create();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (Map.Entry<Direction, Rectangle> entry : areas.entrySet()) {
                Direction direction = entry.getKey();
                boolean underPointer = hovered && hoveredArrow.equals(Optional.of(direction));
                paintArrow(graphics, direction, entry.getValue(), underPointer);
            }
        } finally {
            graphics.dispose();
        }
    }

    private void paintArrow(Graphics2D graphics, Direction direction, Rectangle area, boolean hovered) {
        Color ink = hasProblem(direction) ? ThemeColors.ui("Component.error.focusedBorderColor", FALLBACK_PROBLEM_INK)
                : ThemeColors.accent();
        graphics.setComposite(AlphaComposite.SrcOver.derive(hovered ? HOVERED_OPACITY : RESTING_OPACITY));
        graphics.setColor(ThemeColors.ui("Panel.background", Color.WHITE));
        graphics.fill(MapChrome.outline(area));
        graphics.setColor(ink);
        graphics.setStroke(new BasicStroke(UIScale.scale(BORDER_WIDTH)));
        graphics.draw(MapChrome.outline(area));
        graphics.fill(glyph(direction, area));
    }

    /** A triangle pointing along {@code direction}, centred in {@code area}. */
    private static Path2D glyph(Direction direction, Rectangle area) {
        double centerX = area.getCenterX();
        double centerY = area.getCenterY();
        double reach = area.width * GLYPH_SHARE;
        double length = Math.hypot(direction.horizontal(), direction.vertical());
        double directionX = direction.horizontal() / length;
        double directionY = direction.vertical() / length;
        double sideX = -directionY;
        double sideY = directionX;
        Path2D triangle = new Path2D.Double();
        triangle.moveTo(centerX + directionX * reach, centerY + directionY * reach);
        triangle.lineTo(centerX - directionX * reach + sideX * reach, centerY - directionY * reach + sideY * reach);
        triangle.lineTo(centerX - directionX * reach - sideX * reach, centerY - directionY * reach - sideY * reach);
        triangle.closePath();
        return triangle;
    }
}
