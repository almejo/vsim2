package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.canvas.ManualFrameTicker;
import cl.almejo.vsim.ui.canvas.edges.EdgeGesture;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * The minimap on a fake 400 x 300 pane at zoom 1 (grid units 0..50 by 0..37.5 on screen) over a circuit of 200 x 150
 * grid units, so the circuit does not fit and the map shows in its medium size at the bottom right.
 */
class MinimapHandleTest {

    private static final Dimension PANE = new Dimension(400, 300);
    private static final Color PROBLEM = new Color(0xFF0000);
    private static final MapColours COLOURS = new MapColours(new Color(0xFFFFFF), new Color(0xF0E0A0),
            new Color(0x808080), new Color(0xA00000), new Color(0x00C000), new Color(0x102030), new Color(0x8080FF),
            new Color(0x0050FF), PROBLEM);

    private final AppPreferences preferences = AppPreferences.inMemory();
    private final ManualFrameTicker ticker = new ManualFrameTicker();
    private final List<JPopupMenu> menus = new ArrayList<>();
    private final List<Point2D> menuPoints = new ArrayList<>();
    private FakeMapHost host;

    @BeforeEach
    void create() {
        Messages.initialize(Locale.forLanguageTag("es"));
        host = new FakeMapHost(PANE).part(0, 0).part(196, 146);
    }

    private MinimapHandle handle() {
        return new MinimapHandle(host, preferences, () -> COLOURS,
                new MapSnap(ticker, ticker::now, host::repaint, () -> true), this::openMenu);
    }

    private void openMenu(JPopupMenu menu, Point2D at) {
        menus.add(menu);
        menuPoints.add(at);
    }

    private static CanvasMouseEvent at(Point2D screen) {
        return new CanvasMouseEvent(new Point2D.Double(0, 0), new GridPoint(0, 0), screen,
                CanvasMouseEvent.PRIMARY, false, false, 1);
    }

    private static CanvasMouseEvent at(double x, double y) {
        return at(new Point2D.Double(x, y));
    }

    private static Point2D centerOf(Rectangle area) {
        return new Point2D.Double(area.getCenterX(), area.getCenterY());
    }

    private Point2D viewCenter() {
        return host.viewport().screenToGrid(PANE.width / 2.0, PANE.height / 2.0);
    }

    private static void click(MinimapHandle handle, Point2D point) {
        handle.press(at(point)).release(at(point));
    }

    /** Drags from {@code from} by ({@code deltaX}, {@code deltaY}) in two steps and releases there. */
    private static void drag(MinimapHandle handle, Point2D from, double deltaX, double deltaY) {
        EdgeGesture gesture = handle.press(at(from));
        gesture.drag(at(from.getX() + deltaX / 2, from.getY() + deltaY / 2));
        gesture.drag(at(from.getX() + deltaX, from.getY() + deltaY));
        gesture.release(at(from.getX() + deltaX, from.getY() + deltaY));
    }

    /** A point on the «Mapa» bar, clear of its buttons. */
    private static Point2D onTheBar(MinimapHandle handle) {
        Rectangle map = handle.area();
        return new Point2D.Double(map.x + 20, map.y + 5);
    }

    @Test
    void nothingShowsWhileTheCircuitFits() {
        host = new FakeMapHost(PANE).part(5, 5).part(30, 20);
        MinimapHandle handle = handle();
        assertThat(handle.area().isEmpty()).isTrue();
        assertThat(handle.hitArea(PANE).getBounds2D().isEmpty()).isTrue();
    }

    @Test
    void nothingShowsWhileTheSwitchIsOff() {
        preferences.setShowMinimap(false);
        assertThat(handle().area().isEmpty()).isTrue();
    }

    @Test
    void theMapSitsInTheBottomRightCornerWhenTheCircuitDoesNotFit() {
        Rectangle map = handle().area();
        assertThat(map.isEmpty()).isFalse();
        assertThat(map.getMaxX()).isEqualTo(PANE.width - MapPlacement.CORNER_GAP);
        assertThat(map.getMaxY()).isEqualTo(PANE.height - MapPlacement.CORNER_GAP);
    }

    @Test
    void theMapIsNeverInCaptures() {
        assertThat(handle().shownInCaptures()).isFalse();
    }

    @Test
    void aClickOnTheMapOutsideTheViewBoxTravelsThereAtTheCurrentZoom() {
        MinimapHandle handle = handle();
        click(handle, handle.screenOf(150, 100));
        assertThat(host.travelled).hasSize(1);
        Bounds target = host.travelled.getFirst();
        assertThat(target.x() + target.width() / 2.0).isCloseTo(150, within(1.0));
        assertThat(target.y() + target.height() / 2.0).isCloseTo(100, within(1.0));
        assertThat(viewCenter().getX()).isEqualTo(25.0); // only the travel moves the view
    }

    @Test
    void aClickInsideTheViewBoxDoesNotTravel() {
        MinimapHandle handle = handle();
        click(handle, handle.screenOf(25, 18));
        assertThat(host.travelled).isEmpty();
    }

    @Test
    void draggingTheViewBoxPansTheViewLiveWithoutTravelling() {
        MinimapHandle handle = handle();
        EdgeGesture gesture = handle.press(at(handle.screenOf(25, 18)));
        gesture.drag(at(handle.screenOf(75, 58)));
        assertThat(viewCenter().getX()).isCloseTo(75, within(1e-6));
        assertThat(viewCenter().getY()).isCloseTo(58.75, within(1e-6)); // the grab point stays under the pointer
        gesture.drag(at(handle.screenOf(100, 60)));
        assertThat(viewCenter().getX()).isCloseTo(100, within(1e-6));
        gesture.release(at(handle.screenOf(100, 60)));
        assertThat(host.travelled).isEmpty();
    }

    @Test
    void draggingFromOutsideTheViewBoxFollowsThePointerOncePastFourPixels() {
        MinimapHandle handle = handle();
        Point2D start = handle.screenOf(150, 100);
        EdgeGesture gesture = handle.press(at(start));
        gesture.drag(at(start.getX() + 3, start.getY()));
        assertThat(viewCenter().getX()).isEqualTo(25.0);
        gesture.drag(at(handle.screenOf(160, 110)));
        assertThat(viewCenter().getX()).isCloseTo(160, within(1e-6));
        assertThat(viewCenter().getY()).isCloseTo(110, within(1e-6));
        gesture.release(at(handle.screenOf(160, 110)));
        assertThat(host.travelled).isEmpty();
    }

    @Test
    void theWheelOverTheMapZoomsTheCanvasAtThatPointInTheCanvasSteps() {
        MinimapHandle handle = handle();
        assertThat(handle.wheel(at(handle.screenOf(150, 100)), -1)).isTrue();
        assertThat(host.viewport().zoom()).isCloseTo(1.25, within(1e-9));
        assertThat(viewCenter().getX()).isCloseTo(150, within(1.0));
        assertThat(viewCenter().getY()).isCloseTo(100, within(1.0));
        handle.wheel(at(handle.screenOf(150, 100)), 2);
        assertThat(host.viewport().zoom()).isCloseTo(1.25 / 1.25 / 1.25, within(1e-9));
    }

    @Test
    void aSidewaysWheelOverTheMapIsLeftToTheCanvas() {
        MinimapHandle handle = handle();
        Point2D over = handle.screenOf(150, 100);
        CanvasMouseEvent sideways = new CanvasMouseEvent(new Point2D.Double(0, 0), new GridPoint(0, 0), over,
                CanvasMouseEvent.PRIMARY, true, false, 1);

        assertThat(handle.wheel(sideways, -1)).isFalse();
        assertThat(host.viewport().zoom()).isEqualTo(1.0);
    }

    @Test
    void theWheelOverTheBarIsTakenButZoomsNothing() {
        MinimapHandle handle = handle();
        assertThat(handle.wheel(at(onTheBar(handle)), -1)).isTrue();
        assertThat(host.viewport().zoom()).isEqualTo(1.0);
    }

    @Test
    void hoveringNamesAProblemOnlyNearItsDotNotAnywhereInItsBox() {
        host.problems = List.of(new MapProblem(new Bounds(100, 40, 80, 60), "Cortocircuito"));
        MinimapHandle handle = handle();
        assertThat(handle.tooltipAt(at(handle.screenOf(140, 70)))).isEqualTo("Cortocircuito");
        assertThat(handle.tooltipAt(at(handle.screenOf(104, 44)))).isEmpty();
    }

    @Test
    void hoveringNamesTheFrameThePartAndTheProblemUnderThePointer() {
        host.item(MapItem.Kind.FRAME, new Bounds(0, 0, 40, 30), "Entradas")
                .item(MapItem.Kind.PART, new Bounds(10, 10, 4, 4), "AND");
        host.problems = List.of(new MapProblem(new Bounds(150, 100, 2, 2), "Cortocircuito"));
        MinimapHandle handle = handle();
        assertThat(handle.tooltipAt(at(handle.screenOf(32, 26)))).isEqualTo("Entradas");
        assertThat(handle.tooltipAt(at(handle.screenOf(12, 12)))).isEqualTo("AND · Entradas");
        assertThat(handle.tooltipAt(at(handle.screenOf(151, 101)))).isEqualTo("Cortocircuito");
        assertThat(handle.tooltipAt(at(handle.screenOf(100, 60)))).isEmpty();
    }

    @Test
    void theBarAndItsButtonsSayWhatTheyDo() {
        MinimapHandle handle = handle();
        assertThat(handle.tooltipAt(at(onTheBar(handle)))).isEqualTo("Arrastra para mover el mapa");
        assertThat(handle.tooltipAt(at(centerOf(handle.sizeButtonArea()))))
                .isEqualTo("Tamaño del mapa: mediano (clic: grande)");
        assertThat(handle.tooltipAt(at(centerOf(handle.collapseButtonArea()))))
                .isEqualTo("Contraer el mapa a un botón");
    }

    @Test
    void droppedNearACornerTheMapSnapsIntoItWithAnAnimationAndTheNewPlaceIsRemembered() {
        MinimapHandle handle = handle();
        Rectangle before = handle.area();
        Point2D grab = onTheBar(handle);
        EdgeGesture gesture = handle.press(at(grab));
        double deltaX = 30 - before.x;
        double deltaY = 40 - before.y;
        gesture.drag(at(grab.getX() + deltaX, grab.getY() + deltaY));
        assertThat(handle.area().getLocation()).isEqualTo(new Point(30, 40)); // it follows the pointer
        gesture.release(at(grab.getX() + deltaX, grab.getY() + deltaY));

        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT.inCorner(MapCorner.TOP_LEFT));
        assertThat(handle.area().getLocation()).isEqualTo(new Point(30, 40)); // the animation starts where dropped
        assertThat(ticker.isRunning()).isTrue();
        ticker.advance(100);
        assertThat(handle.area().x).isBetween(MapPlacement.CORNER_GAP, 30);
        ticker.finish();
        assertThat(handle.area().getLocation())
                .isEqualTo(new Point(MapPlacement.CORNER_GAP, MapPlacement.CORNER_GAP));
    }

    @Test
    void droppedAwayFromTheCornersTheMapStaysAnchoredToTheNearestCornerWithItsOffset() {
        MinimapHandle handle = handle();
        Rectangle before = handle.area();
        drag(handle, onTheBar(handle), 150 - before.x, 100 - before.y);

        assertThat(preferences.minimapPlacement()).isEqualTo(new MapPlacement(MapCorner.BOTTOM_RIGHT,
                PANE.width - 150 - before.width, PANE.height - 100 - before.height, MapSize.MEDIUM, false));
        ticker.finish();
        assertThat(handle.area().getLocation()).isEqualTo(new Point(150, 100));
    }

    @Test
    void cancellingAMoveLeavesTheMapWhereItWas() {
        MinimapHandle handle = handle();
        Rectangle before = handle.area();
        EdgeGesture gesture = handle.press(at(onTheBar(handle)));
        gesture.drag(at(100, 100));
        gesture.cancel();
        assertThat(handle.area()).isEqualTo(before);
        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT);
    }

    @Test
    void theSizeButtonCyclesTheThreeSizes() {
        MinimapHandle handle = handle();
        click(handle, centerOf(handle.sizeButtonArea()));
        assertThat(preferences.minimapPlacement().size()).isEqualTo(MapSize.LARGE);
        click(handle, centerOf(handle.sizeButtonArea()));
        assertThat(preferences.minimapPlacement().size()).isEqualTo(MapSize.SMALL);
        click(handle, centerOf(handle.sizeButtonArea()));
        assertThat(preferences.minimapPlacement().size()).isEqualTo(MapSize.MEDIUM);
    }

    @Test
    void theCollapseButtonTurnsTheMapIntoASmallButtonInItsCorner() {
        MinimapHandle handle = handle();
        click(handle, centerOf(handle.collapseButtonArea()));
        assertThat(preferences.minimapPlacement().collapsed()).isTrue();
        Rectangle button = handle.area();
        assertThat(button.width).isEqualTo(button.height).isLessThan(60);
        assertThat(button.getMaxX()).isEqualTo(PANE.width - MapPlacement.CORNER_GAP);
        assertThat(handle.tooltipAt(at(centerOf(button)))).isEqualTo("Mostrar el mapa (arrástralo para moverlo)");
    }

    @Test
    void aPressOnTheButtonThatMovesFourPixelsOrLessIsAClickThatOpensTheMap() {
        preferences.setMinimapPlacement(MapPlacement.DEFAULT.withCollapsed(true));
        MinimapHandle handle = handle();
        drag(handle, centerOf(handle.area()), -4, 0);
        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT);
    }

    @Test
    void aPressOnTheButtonThatMovesMoreThanFourPixelsIsADragAndTheMapStaysCollapsed() {
        preferences.setMinimapPlacement(MapPlacement.DEFAULT.withCollapsed(true));
        MinimapHandle handle = handle();
        drag(handle, centerOf(handle.area()), -5, 0);
        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT.withCollapsed(true));
        Rectangle button = handle.area();
        drag(handle, centerOf(button), 150 - button.x, 100 - button.y);
        assertThat(preferences.minimapPlacement())
                .isEqualTo(new MapPlacement(MapCorner.TOP_LEFT, 150, 100, MapSize.MEDIUM, true));
    }

    @Test
    void aRightClickOpensTheMapsMenuWhereThePointerIs() {
        MinimapHandle handle = handle();
        Point2D point = onTheBar(handle);
        handle.contextMenu(at(point));
        assertThat(menus).hasSize(1);
        assertThat(menuPoints).containsExactly(point);
        JMenu moveTo = (JMenu) menus.getFirst().getComponent(0);
        assertThat(moveTo.getText()).isEqualTo("Mover a");
        JMenuItem topLeft = moveTo.getItem(0);
        assertThat(topLeft.getText()).isEqualTo("Arriba a la izquierda");
        topLeft.doClick();
        assertThat(preferences.minimapPlacement().corner()).isEqualTo(MapCorner.TOP_LEFT);
        ticker.finish();
        assertThat(handle.area().getLocation())
                .isEqualTo(new Point(MapPlacement.CORNER_GAP, MapPlacement.CORNER_GAP));
    }

    @Test
    void theMapMovesToTheOtherBottomCornerWhileThePresentarPanelCoversItWithoutSavingIt() {
        host.presentPanel = Optional.of(new Rectangle(250, 150, 150, 150));
        Rectangle map = handle().area();
        assertThat(map.x).isEqualTo(MapPlacement.CORNER_GAP);
        assertThat(map.getMaxY()).isEqualTo(PANE.height - MapPlacement.CORNER_GAP);
        assertThat(preferences.minimapPlacement()).isEqualTo(MapPlacement.DEFAULT);
    }

    @Test
    void theProblemsAreRedDotsOnTheMap() {
        host.problems = List.of(new MapProblem(new Bounds(150, 100, 2, 2), "Cortocircuito"));
        MinimapHandle handle = handle();
        BufferedImage image = new BufferedImage(PANE.width, PANE.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        handle.paint(graphics, PANE, false);
        graphics.dispose();
        Point2D dot = handle.screenOf(151, 101);
        assertThat(new Color(image.getRGB((int) dot.getX(), (int) dot.getY()), true)).isEqualTo(PROBLEM);
    }
}
