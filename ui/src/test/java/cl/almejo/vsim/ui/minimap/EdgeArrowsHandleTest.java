package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.canvas.edges.EdgeGesture;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The edge arrows on a fake host: a 400 x 300 pane at zoom 1 shows grid units 0..50 by 0..37.5. */
class EdgeArrowsHandleTest {

    private static final Dimension PANE = new Dimension(400, 300);

    private static final class FakeHost implements MapHost {
        private final Viewport viewport = new Viewport();
        private final List<MapItem> items = new ArrayList<>();
        private final List<Bounds> travelled = new ArrayList<>();
        private List<MapProblem> problems = List.of();

        @Override
        public Viewport viewport() {
            return viewport;
        }

        @Override
        public Dimension size() {
            return PANE;
        }

        @Override
        public MapContent content() {
            return new MapContent() {
                @Override
                public long revision() {
                    return items.size();
                }

                @Override
                public List<MapItem> items() {
                    return items;
                }

                @Override
                public List<MapLine> lines() {
                    return List.of();
                }

                @Override
                public Optional<Bounds> extent() {
                    Bounds extent = null;
                    for (MapItem item : items) {
                        extent = extent == null ? item.bounds() : extent.union(item.bounds());
                    }
                    return Optional.ofNullable(extent);
                }
            };
        }

        @Override
        public List<MapProblem> problems() {
            return problems;
        }

        @Override
        public void travelTo(Bounds bounds) {
            travelled.add(bounds);
        }

        @Override
        public void repaint() {
        }

        @Override
        public Optional<Rectangle> presentPanelArea() {
            return Optional.empty();
        }

        FakeHost part(int x, int y) {
            items.add(new MapItem(MapItem.Kind.PART, new Bounds(x, y, 4, 4), ""));
            return this;
        }
    }

    private boolean enabled = true;
    private Rectangle mapArea = new Rectangle();

    private EdgeArrowsHandle handleOn(FakeHost host) {
        return new EdgeArrowsHandle(host, () -> enabled, () -> mapArea);
    }

    private static CanvasMouseEvent at(Point2D screen) {
        return new CanvasMouseEvent(new Point2D.Double(0, 0), new GridPoint(0, 0), screen,
                CanvasMouseEvent.PRIMARY, false, false, 1);
    }

    private static Point2D centerOf(Rectangle area) {
        return new Point2D.Double(area.getCenterX(), area.getCenterY());
    }

    @Test
    void aCircuitThatFitsHasNoArrowsAndTakesNoPress() {
        FakeHost host = new FakeHost().part(5, 5).part(30, 20);
        EdgeArrowsHandle handle = handleOn(host);
        assertThat(handle.arrowAreas(PANE)).isEmpty();
        assertThat(handle.hitArea(PANE).getBounds2D().isEmpty()).isTrue();
    }

    @Test
    void anEmptyCircuitHasNoArrows() {
        assertThat(handleOn(new FakeHost()).arrowAreas(PANE)).isEmpty();
    }

    @Test
    void turnedOffThereAreNoArrowsEvenWhenTheCircuitDoesNotFit() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10);
        enabled = false;
        assertThat(handleOn(host).arrowAreas(PANE)).isEmpty();
    }

    @Test
    void arrowsSitOnlyWhereThereArePartsBehindTheEdge() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10).part(20, 100);
        Map<Direction, Rectangle> areas = handleOn(host).arrowAreas(PANE);
        assertThat(areas).containsOnlyKeys(Direction.EAST, Direction.SOUTH);
        assertThat(areas.get(Direction.EAST).getMaxX()).isLessThanOrEqualTo(PANE.width);
        assertThat(areas.get(Direction.EAST).getCenterY()).isBetween(10 * 8.0, 14 * 8.0 + 20);
        assertThat(areas.get(Direction.SOUTH).getMaxY()).isLessThanOrEqualTo(PANE.height);
        assertThat(areas.get(Direction.SOUTH).getCenterX()).isBetween(20 * 8.0 - 5, 24 * 8.0 + 5);
    }

    @Test
    void cornerArrowsSitInTheCorners() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 100).part(-80, -60);
        Map<Direction, Rectangle> areas = handleOn(host).arrowAreas(PANE);
        assertThat(areas).containsOnlyKeys(Direction.SOUTH_EAST, Direction.NORTH_WEST);
        assertThat(areas.get(Direction.SOUTH_EAST).getCenterX()).isGreaterThan(PANE.width / 2.0);
        assertThat(areas.get(Direction.SOUTH_EAST).getCenterY()).isGreaterThan(PANE.height / 2.0);
        assertThat(areas.get(Direction.NORTH_WEST).getCenterX()).isLessThan(PANE.width / 2.0);
        assertThat(areas.get(Direction.NORTH_WEST).getCenterY()).isLessThan(PANE.height / 2.0);
    }

    @Test
    void theTooltipCountsThePartsInTheDirectionSingularAndPlural() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10).part(130, 12).part(20, 100);
        EdgeArrowsHandle handle = handleOn(host);
        Map<Direction, Rectangle> areas = handle.arrowAreas(PANE);
        assertThat(handle.tooltipAt(at(centerOf(areas.get(Direction.EAST))))).isEqualTo("2 piezas a la derecha");
        assertThat(handle.tooltipAt(at(centerOf(areas.get(Direction.SOUTH))))).isEqualTo("1 pieza abajo");
    }

    @Test
    void theTooltipAddsTheProblemWhenOneLiesThatWay() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10);
        host.problems = List.of(new MapProblem(new Bounds(121, 11, 1, 1), "Cortocircuito"));
        EdgeArrowsHandle handle = handleOn(host);
        Rectangle east = handle.arrowAreas(PANE).get(Direction.EAST);
        assertThat(handle.tooltipAt(at(centerOf(east)))).isEqualTo("1 pieza a la derecha · 1 problema");
        assertThat(handle.hasProblem(Direction.EAST)).isTrue();
    }

    @Test
    void theTooltipSaysHowManyProblemsLieThatWay() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10);
        host.problems = List.of(new MapProblem(new Bounds(121, 11, 1, 1), "Cortocircuito"),
                new MapProblem(new Bounds(130, 20, 1, 1), "Sin conectar"));
        EdgeArrowsHandle handle = handleOn(host);
        Rectangle east = handle.arrowAreas(PANE).get(Direction.EAST);
        assertThat(handle.tooltipAt(at(centerOf(east)))).isEqualTo("1 pieza a la derecha · 2 problemas");
    }

    @Test
    void aClickOnAnArrowTravelsToTheNearestPartThatWay() {
        FakeHost host = new FakeHost().part(5, 5).part(200, 10).part(120, 12);
        EdgeArrowsHandle handle = handleOn(host);
        Point2D onArrow = centerOf(handle.arrowAreas(PANE).get(Direction.EAST));
        EdgeGesture gesture = handle.press(at(onArrow));
        gesture.release(at(onArrow));
        assertThat(host.travelled).containsExactly(new Bounds(120, 12, 4, 4));
    }

    @Test
    void releasingOutsideTheArrowDoesNotTravel() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10);
        EdgeArrowsHandle handle = handleOn(host);
        Point2D onArrow = centerOf(handle.arrowAreas(PANE).get(Direction.EAST));
        EdgeGesture gesture = handle.press(at(onArrow));
        gesture.drag(at(new Point2D.Double(10, 10)));
        gesture.release(at(new Point2D.Double(10, 10)));
        assertThat(host.travelled).isEmpty();
    }

    @Test
    void aPressOutsideAnyArrowIsNotClaimed() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10);
        EdgeArrowsHandle handle = handleOn(host);
        Point2D elsewhere = new Point2D.Double(100, 100);
        assertThat(handle.hitArea(PANE).contains(elsewhere)).isFalse();
        assertThat(handle.claims(at(elsewhere))).isFalse();
        Point2D onArrow = centerOf(handle.arrowAreas(PANE).get(Direction.EAST));
        assertThat(handle.hitArea(PANE).contains(onArrow)).isTrue();
        assertThat(handle.claims(at(onArrow))).isTrue();
    }

    @Test
    void anArrowThatWouldFallUnderTheMapSlidesAlongItsEdgePastIt() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10).part(120, 20).part(120, 30);
        Rectangle free = handleOn(host).arrowAreas(PANE).get(Direction.EAST);
        mapArea = new Rectangle(free.x - 20, free.y - 10, 120, 40);
        Rectangle slid = handleOn(host).arrowAreas(PANE).get(Direction.EAST);
        assertThat(slid.intersects(mapArea)).isFalse();
        assertThat(slid.x).isEqualTo(free.x);
        assertThat(slid.y).isNotEqualTo(free.y);
        assertThat(slid.y).isBetween(0, PANE.height - slid.height);
    }

    @Test
    void aCornerArrowAvoidsTheMapInTheSameCorner() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 100);
        Rectangle free = handleOn(host).arrowAreas(PANE).get(Direction.SOUTH_EAST);
        mapArea = new Rectangle(PANE.width - 12 - 220, PANE.height - 12 - 140, 220, 140);
        Rectangle slid = handleOn(host).arrowAreas(PANE).get(Direction.SOUTH_EAST);
        assertThat(free.intersects(mapArea)).isTrue();
        assertThat(slid.intersects(mapArea)).isFalse();
    }

    @Test
    void panningTheViewRecomputesTheArrows() {
        FakeHost host = new FakeHost().part(5, 5).part(120, 10);
        EdgeArrowsHandle handle = handleOn(host);
        assertThat(handle.arrowAreas(PANE)).containsOnlyKeys(Direction.EAST);
        host.viewport.panBy(-100 * 8, 0);
        assertThat(handle.arrowAreas(PANE)).containsOnlyKeys(Direction.WEST);
    }

    @Test
    void theArrowsAreNotInCaptures() {
        assertThat(handleOn(new FakeHost()).shownInCaptures()).isFalse();
    }
}
