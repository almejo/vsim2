package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.canvas.FrameTicker;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.canvas.edges.EdgeGesture;
import cl.almejo.vsim.ui.canvas.edges.EdgeHandle;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComponent;
import javax.swing.JPopupMenu;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The minimap (spec §1–§3): while the circuit does not fit in the pane, a small picture of the whole of it in a corner,
 * with the view box and the problems' red dots, under a «Mapa» bar that drags it anywhere (snapping into a corner near
 * one), cycles its size (⤢) and collapses it to a button («–»). A click on the picture travels there, a drag pans the
 * view live, the wheel zooms the canvas at that point, and hovering names what is under the pointer. The place is one
 * shared preference; while the AI's «Presentar» panel covers it the map shows in the other corner, unsaved.
 *
 * <p>A frame of the map is one cached image ({@link MapPicture}) plus the view box and the dots: the circuit is never
 * painted again for it. Captures leave it out. EDT only.
 */
public final class MinimapHandle implements EdgeHandle {

    /** Above the rulers and their corner, below the split grips. */
    static final int PRIORITY = 35;
    /** A press that moves farther than this, in pixels, is a drag; a shorter one is a click (spec §1). */
    static final double DRAG_THRESHOLD = 4;
    private static final int FRAME_MILLISECONDS = 16;
    /* Hovering finds what lies this many map pixels around the pointer, so a 1 px part can still be named. */
    private static final double HOVER_SLACK = 3;

    private final MapHost host;
    private final AppPreferences preferences;
    private final Supplier<MapColours> colours;
    private final MapSnap snap;
    private final MapMenu.Opener menuOpener;
    private final MapPicture picture = new MapPicture();
    /** The top-left corner of the map or its button while the user drags it; empty otherwise. */
    private Optional<Point> dragged = Optional.empty();

    /** What lies under a point of the pane, on the map. */
    enum Region { NONE, BUTTON, BAR, SIZE, COLLAPSE, PICTURE }

    /**
     * @param host        the canvas the map lives on
     * @param preferences the switch, the shared place of the map and whether animations are on
     * @param colours     the map's colours, read at each paint from the canvas's scheme
     * @param snap        the glide into a corner after a drop or «Mover a ▸»
     * @param menuOpener  shows the right-click menu
     */
    MinimapHandle(MapHost host, AppPreferences preferences, Supplier<MapColours> colours, MapSnap snap,
                  MapMenu.Opener menuOpener) {
        this.host = Objects.requireNonNull(host, "host");
        this.preferences = Objects.requireNonNull(preferences, "preferences");
        this.colours = Objects.requireNonNull(colours, "colours");
        this.snap = Objects.requireNonNull(snap, "snap");
        this.menuOpener = Objects.requireNonNull(menuOpener, "menuOpener");
    }

    /**
     * The map of {@code canvas} (a circuit pane, a machine's diagram) as the editor runs it: the glide on a Swing timer
     * and the right-click menu shown over {@code canvas}.
     */
    public static MinimapHandle on(JComponent canvas, MapHost host, AppPreferences preferences,
                                   Supplier<MapColours> colours) {
        MapSnap snap = new MapSnap(FrameTicker.swing(FRAME_MILLISECONDS), () -> System.nanoTime() / 1_000_000,
                host::repaint, preferences::animations);
        return new MinimapHandle(host, preferences, colours, snap, (menu, at) -> showMenu(canvas, menu, at));
    }

    private static void showMenu(JComponent canvas, JPopupMenu menu, Point2D at) {
        if (canvas.isShowing()) {
            menu.show(canvas, (int) Math.round(at.getX()), (int) Math.round(at.getY()));
        }
    }

    /** Whether the map (or its button) is there: the switch is on and the circuit does not fit. */
    private boolean isShown() {
        return preferences.showMinimap() && HostView.circuitOverflows(host);
    }

    /** Where the map or its button is in the pane now, in logical pixels; empty while it is not shown. */
    public Rectangle area() {
        return isShown() ? currentBounds(host.size()) : new Rectangle();
    }

    /** Stops the glide (the pane goes away or the switch turns off). */
    public void dispose() {
        snap.stop();
    }

    private MapPlacement placement() {
        return preferences.minimapPlacement();
    }

    private MapPlace place() {
        MapPlace place = new MapPlace(placement(), UIScale.getUserScaleFactor());
        return host.presentPanelArea().map(place::avoiding).orElse(place);
    }

    private Rectangle placedBounds(Dimension pane) {
        MapPlacement placement = placement();
        return place().bounds(pane, placement.size(), placement.collapsed());
    }

    private Rectangle currentBounds(Dimension pane) {
        Rectangle placed = placedBounds(pane);
        return dragged.map(topLeft -> new Rectangle(topLeft, placed.getSize())).orElseGet(() -> snap.at(placed));
    }

    private Rectangle barArea(Rectangle map) {
        Rectangle picture = place().pictureArea(map);
        return new Rectangle(map.x, map.y, map.width, picture.y - map.y);
    }

    /** ⤢ on the bar, in pane pixels. */
    Rectangle sizeButtonArea() {
        return MapChrome.sizeButton(barArea(area()));
    }

    /** «–» on the bar, in pane pixels. */
    Rectangle collapseButtonArea() {
        return MapChrome.collapseButton(barArea(area()));
    }

    private Rectangle pictureArea() {
        return place().pictureArea(area());
    }

    private MapPicture.Layout layout(Rectangle pictureArea) {
        return MapPicture.Layout.fitting(host.content().extent(), pictureArea.getSize());
    }

    /** The grid point under {@code screen}, a point of the pane over the picture. */
    private Point2D gridAt(Point2D screen) {
        Rectangle pictureArea = pictureArea();
        return layout(pictureArea).toGrid(screen.getX() - pictureArea.x, screen.getY() - pictureArea.y);
    }

    /** Where grid point ({@code gridX}, {@code gridY}) is drawn on the map, in pane pixels; for the tests. */
    Point2D screenOf(double gridX, double gridY) {
        Rectangle pictureArea = pictureArea();
        MapPicture.Layout layout = layout(pictureArea);
        return new Point2D.Double(pictureArea.x + layout.toMapX(gridX), pictureArea.y + layout.toMapY(gridY));
    }

    Region regionAt(Point2D point) {
        Rectangle map = area();
        if (!map.contains(point)) {
            return Region.NONE;
        }
        if (placement().collapsed()) {
            return Region.BUTTON;
        }
        Rectangle bar = barArea(map);
        if (MapChrome.collapseButton(bar).contains(point)) {
            return Region.COLLAPSE;
        }
        if (MapChrome.sizeButton(bar).contains(point)) {
            return Region.SIZE;
        }
        return bar.contains(point) ? Region.BAR : Region.PICTURE;
    }

    private boolean inViewBox(Point2D grid) {
        return HostView.viewInGrid(host).filter(view -> view.contains(grid)).isPresent();
    }

    @Override
    public Shape hitArea(Dimension canvasSize) {
        return area();
    }

    @Override
    public int priority() {
        return PRIORITY;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getDefaultCursor();
    }

    @Override
    public Cursor cursorAt(CanvasMouseEvent event) {
        Point2D point = event.screenPosition();
        return switch (regionAt(point)) {
            case BAR -> Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR);
            case PICTURE -> Cursor.getPredefinedCursor(inViewBox(gridAt(point)) ? Cursor.MOVE_CURSOR
                    : Cursor.HAND_CURSOR);
            case BUTTON, SIZE, COLLAPSE -> Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
            case NONE -> cursor();
        };
    }

    @Override
    public String tooltip() {
        return "";
    }

    @Override
    public String tooltipAt(CanvasMouseEvent event) {
        Point2D point = event.screenPosition();
        return switch (regionAt(point)) {
            case BAR -> Messages.text("minimap.bar.tooltip");
            case SIZE -> Messages.format("minimap.size.tooltip", sizeName(placement().size()),
                    sizeName(placement().size().next()));
            case COLLAPSE -> Messages.text("minimap.collapse.tooltip");
            case BUTTON -> Messages.text("minimap.button.tooltip");
            case PICTURE -> MapNames.under(host, gridAt(point), HOVER_SLACK / layout(pictureArea()).scale());
            case NONE -> "";
        };
    }

    private static String sizeName(MapSize size) {
        return switch (size) {
            case SMALL -> Messages.text("minimap.size.SMALL");
            case MEDIUM -> Messages.text("minimap.size.MEDIUM");
            case LARGE -> Messages.text("minimap.size.LARGE");
        };
    }

    @Override
    public boolean shownInCaptures() {
        return false;
    }

    @Override
    public void contextMenu(CanvasMouseEvent event) {
        menuOpener.open(MapMenu.of(placement(), this::moveTo), event.screenPosition());
    }

    @Override
    public boolean wheel(CanvasMouseEvent event, double rotation) {
        Region region = regionAt(event.screenPosition());
        if (region == Region.PICTURE) {
            Point2D grid = gridAt(event.screenPosition());
            double zoom = Viewport.clampZoom(host.viewport().zoom() * Math.pow(Viewport.ZOOM_STEP, -rotation));
            host.show(new ViewState(zoom, grid.getX(), grid.getY()));
        }
        return region != Region.NONE;
    }

    @Override
    public EdgeGesture press(CanvasMouseEvent event) {
        Point2D point = event.screenPosition();
        return switch (regionAt(point)) {
            case BAR -> new MoveGesture(point, false);
            case BUTTON -> new MoveGesture(point, true);
            case SIZE -> new ClickGesture(Region.SIZE, () -> moveTo(placement().withSize(placement().size().next())));
            case COLLAPSE -> new ClickGesture(Region.COLLAPSE, () -> moveTo(placement().withCollapsed(true)));
            case PICTURE -> new ViewGesture(point);
            case NONE -> new ClickGesture(Region.NONE, () -> { });
        };
    }

    /**
     * Saves {@code next} as the map's place: it glides there from where it is drawn now when its corner or offset
     * changed («Mover a ▸»), and changes at once when only its size or state did (⤢, «–», the button's click).
     */
    private void moveTo(MapPlacement next) {
        MapPlacement current = placement();
        if (next.corner() == current.corner() && next.offsetX() == current.offsetX()
                && next.offsetY() == current.offsetY()) {
            snap.stop();
            preferences.setMinimapPlacement(next);
            host.repaint();
        } else {
            glideTo(next, currentBounds(host.size()).getLocation());
        }
    }

    /** Saves {@code next} as the map's place and glides there from top-left corner {@code from}. */
    private void glideTo(MapPlacement next, Point from) {
        preferences.setMinimapPlacement(next);
        snap.start(from);
        host.repaint();
    }

    /** Centres the view on {@code target} (grid units) at once, keeping the zoom: a live drag on the map. */
    private void panTo(Point2D target) {
        Viewport viewport = host.viewport();
        Dimension size = host.size();
        Point2D center = viewport.screenToGrid(size.width / 2.0, size.height / 2.0);
        double pixels = viewport.pixelsPerUnit();
        viewport.panBy((center.getX() - target.getX()) * pixels, (center.getY() - target.getY()) * pixels);
        host.repaint();
    }

    @Override
    public void paint(Graphics2D screenGraphics, Dimension canvasSize, boolean hovered) {
        if (!isShown()) {
            return;
        }
        Rectangle map = currentBounds(canvasSize);
        if (placement().collapsed()) {
            MapChrome.paintButton(screenGraphics, map, hovered);
            return;
        }
        Rectangle pictureArea = place().pictureArea(map);
        MapChrome.paintPanel(screenGraphics, map, barArea(map));
        paintPicture(screenGraphics, map, pictureArea);
        MapChrome.paintBorder(screenGraphics, map, hovered);
    }

    private void paintPicture(Graphics2D screenGraphics, Rectangle map, Rectangle pictureArea) {
        if (pictureArea.isEmpty()) {
            return;
        }
        MapColours current = colours.get();
        double deviceScale = Math.max(1, screenGraphics.getTransform().getScaleX());
        BufferedImage image = picture.image(host.content(), pictureArea.getSize(), deviceScale, current);
        Graphics2D graphics = (Graphics2D) screenGraphics.create();
        try {
            graphics.clip(MapChrome.outline(map));
            graphics.clip(pictureArea);
            graphics.drawImage(image, pictureArea.x, pictureArea.y, pictureArea.width, pictureArea.height, null);
            graphics.translate(pictureArea.x, pictureArea.y);
            HostView.viewInGrid(host).ifPresent(view -> picture.paintViewBox(graphics, view, current));
            picture.paintProblems(graphics, host.problems(), current);
        } finally {
            graphics.dispose();
        }
    }

    /** A press on the «Mapa» bar or on the collapsed button: past 4 px it drags the map, else it is a click. */
    private final class MoveGesture implements EdgeGesture {
        private final Point2D pressedAt;
        private final Rectangle startBounds;
        private final boolean onButton;
        private boolean moving;

        MoveGesture(Point2D pressedAt, boolean onButton) {
            this.pressedAt = pressedAt;
            this.startBounds = currentBounds(host.size());
            this.onButton = onButton;
        }

        @Override
        public void drag(CanvasMouseEvent event) {
            Point2D point = event.screenPosition();
            if (!moving && point.distance(pressedAt) <= DRAG_THRESHOLD) {
                return;
            }
            moving = true;
            snap.stop();
            Dimension pane = host.size();
            int left = (int) Math.round(startBounds.x + point.getX() - pressedAt.getX());
            int top = (int) Math.round(startBounds.y + point.getY() - pressedAt.getY());
            dragged = Optional.of(new Point(Math.max(0, Math.min(pane.width - startBounds.width, left)),
                    Math.max(0, Math.min(pane.height - startBounds.height, top))));
            host.repaint();
        }

        @Override
        public void release(CanvasMouseEvent event) {
            drag(event);
            Optional<Point> dropped = dragged;
            dragged = Optional.empty();
            if (moving && dropped.isPresent()) {
                glideTo(place().dropAt(dropped.get(), host.size()), dropped.get());
            } else if (onButton) {
                moveTo(placement().withCollapsed(false));
            }
        }

        @Override
        public void cancel() {
            dragged = Optional.empty();
            host.repaint();
        }
    }

    /** A press on the picture: a drag pans the view live; a click outside the view box travels there. */
    private final class ViewGesture implements EdgeGesture {
        private final Point2D pressedAt;
        /** From the pointer's grid point to the view's centre: the part of the view box that was grabbed. */
        private final Point2D grab;
        private boolean following;

        ViewGesture(Point2D pressedAt) {
            this.pressedAt = pressedAt;
            Point2D grid = gridAt(pressedAt);
            Optional<Rectangle2D> view = HostView.viewInGrid(host).filter(shown -> shown.contains(grid));
            this.following = view.isPresent();
            this.grab = view.map(shown -> (Point2D) new Point2D.Double(shown.getCenterX() - grid.getX(),
                    shown.getCenterY() - grid.getY())).orElseGet(Point2D.Double::new);
        }

        @Override
        public void drag(CanvasMouseEvent event) {
            Point2D point = event.screenPosition();
            if (!following && point.distance(pressedAt) <= DRAG_THRESHOLD) {
                return;
            }
            following = true;
            Point2D grid = gridAt(point);
            panTo(new Point2D.Double(grid.getX() + grab.getX(), grid.getY() + grab.getY()));
        }

        @Override
        public void release(CanvasMouseEvent event) {
            if (following) {
                return;
            }
            Point2D grid = gridAt(pressedAt);
            host.travelTo(new Bounds((int) Math.floor(grid.getX()), (int) Math.floor(grid.getY()), 1, 1));
        }

        @Override
        public void cancel() {
            // the view stays where the drag left it, as after a pan by hand
        }
    }

    /** A press on one of the bar's buttons: it acts when released over the same button. */
    private final class ClickGesture implements EdgeGesture {
        private final Region region;
        private final Runnable action;

        ClickGesture(Region region, Runnable action) {
            this.region = region;
            this.action = action;
        }

        @Override
        public void drag(CanvasMouseEvent event) {
            // a button takes clicks only
        }

        @Override
        public void release(CanvasMouseEvent event) {
            if (region != Region.NONE && regionAt(event.screenPosition()) == region) {
                action.run();
            }
        }

        @Override
        public void cancel() {
            // nothing started
        }
    }
}
