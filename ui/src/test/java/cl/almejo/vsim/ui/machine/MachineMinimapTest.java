package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.edges.EdgeHandle;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.minimap.EdgeArrowsHandle;
import cl.almejo.vsim.ui.minimap.MapItem;
import cl.almejo.vsim.ui.minimap.MinimapHandle;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The edge arrows and the map on a machine's diagram (minimapa T7), on the «Semáforo» sample: eight states spread over
 * 2 000 x 1 000 diagram pixels, «Falla» with no arrow into it.
 */
class MachineMinimapTest {

    private static final Path SAMPLE = Path.of("src/test/resources/cl/almejo/vsim/ui/minimap/semaforo.vsim");
    private static final String MACHINE_ID = "semaforo-ancho";
    private static final int PIXELS = 8;
    private static final int WIDTH = 800;
    private static final int HEIGHT = 400;

    private final AppPreferences preferences = AppPreferences.inMemory();
    private OpenDocument document;
    private OpenDocument place;
    private MachineCanvas canvas;
    private Runnable uninstall;

    @BeforeEach
    void create() throws Exception {
        Messages.initialize(Messages.SPANISH);
        document = OpenDocument.open(SAMPLE, StandardComponentTypes.registry());
        place = document.openBody(MACHINE_ID, Optional.empty());
        canvas = new MachineCanvas(place, MACHINE_ID, new MachineSelection(), () -> ColorScheme.LIGHT);
        canvas.setSize(WIDTH, HEIGHT);
        uninstall = MachineMinimap.install(canvas, preferences);
        // «Rojo», at full size: most of the diagram is off the pane
        canvas.viewport().showAt(1.0, 150.0 / PIXELS, 150.0 / PIXELS, WIDTH, HEIGHT);
    }

    @AfterEach
    void close() {
        uninstall.run();
        canvas.dispose();
        place.close();
        document.close();
    }

    private <T extends EdgeHandle> T handle(Class<T> type) {
        return canvas.edgeHandles().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private CanvasMouseEvent eventAt(int x, int y) {
        Point2D grid = canvas.viewport().screenToGrid(x, y);
        return new CanvasMouseEvent(grid, new GridPoint((int) grid.getX(), (int) grid.getY()),
                new Point2D.Double(x, y), CanvasMouseEvent.PRIMARY, false, false, 1);
    }

    /** What the arrows say over every point of theirs: one tooltip per distinct text. */
    private Set<String> arrowTooltips() {
        EdgeArrowsHandle arrows = handle(EdgeArrowsHandle.class);
        java.awt.Shape area = arrows.hitArea(canvas.getSize());
        Rectangle box = area.getBounds();
        Set<String> texts = new TreeSet<>();
        for (int x = box.x; x < box.x + box.width; x += 3) {
            for (int y = box.y; y < box.y + box.height; y += 3) {
                if (area.contains(x, y)) {
                    texts.add(arrows.tooltipAt(eventAt(x, y)));
                }
            }
        }
        return texts;
    }

    private void mouse(int id, int x, int y) {
        canvas.dispatchEvent(new MouseEvent(canvas, id, System.currentTimeMillis(), 0, x, y, 1, false,
                MouseEvent.BUTTON1));
    }

    @Test
    void theBoxesAreTheStatesAndTheTransitions() {
        MachineBoxes boxes = new MachineBoxes(canvas::machine);

        assertThat(boxes.items()).hasSize(8).allMatch(item -> item.kind() == MapItem.Kind.PART);
        assertThat(boxes.items()).extracting(MapItem::name).contains("Rojo", "Falla", "Verde parpadeo");
        assertThat(boxes.lines()).hasSize(9);
        assertThat(boxes.extent()).isPresent();
        assertThat(boxes.extent().orElseThrow().x()).isLessThan(150 / PIXELS);
        assertThat(boxes.extent().orElseThrow().x() + boxes.extent().orElseThrow().width())
                .isGreaterThan(1900 / PIXELS);
    }

    @Test
    void theRevisionChangesWithEveryEditOfTheMachineAndWithNothingElse() {
        MachineBoxes boxes = new MachineBoxes(canvas::machine);
        long first = boxes.revision();

        assertThat(boxes.revision()).isEqualTo(first);
        canvas.edit(machine -> MachineEdits.withMoved(machine, Set.of("falla"), Set.of(), Set.of(), 40, 0));

        assertThat(boxes.revision()).isGreaterThan(first);
        assertThat(boxes.items()).filteredOn(item -> item.name().equals("Falla")).singleElement()
                .satisfies(item -> assertThat(item.bounds().x()).isGreaterThan((1900 - 40) / PIXELS));
    }

    @Test
    void theUnreachableStateIsAProblemOfTheHost() {
        MachineMapHost host = new MachineMapHost(canvas);

        assertThat(host.problems()).anySatisfy(problem -> {
            assertThat(problem.bounds().x()).isGreaterThanOrEqualTo(1800 / PIXELS);
            assertThat(problem.text()).contains("Falla");
        });
    }

    @Test
    void arrowsPointTowardTheFarStatesAndOneOfThemSaysItHasAProblem() {
        EdgeArrowsHandle arrows = handle(EdgeArrowsHandle.class);

        assertThat(arrows.hitArea(canvas.getSize()).getBounds().isEmpty()).isFalse();
        assertThat(arrowTooltips()).anyMatch(text -> text.contains("problema"))
                .anyMatch(text -> text.contains("pieza"));
    }

    @Test
    void theMapAppearsInACornerWhileTheDiagramDoesNotFit() {
        Rectangle map = handle(MinimapHandle.class).area();

        assertThat(map.isEmpty()).isFalse();
        assertThat(canvas.getBounds().contains(map)).isTrue();
    }

    @Test
    void aClickOnTheMapTravelsThereAndNeverReachesTheDiagramsMouse() {
        AtomicInteger reached = new AtomicInteger();
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                reached.incrementAndGet();
            }
        });
        Rectangle map = handle(MinimapHandle.class).area();
        int x = map.x + map.width - 12; // near the right end of the picture: «Falla» is over there
        int y = map.y + map.height - 12;

        mouse(MouseEvent.MOUSE_PRESSED, x, y);
        mouse(MouseEvent.MOUSE_RELEASED, x, y);

        assertThat(reached.get()).isZero();
        Point2D centre = canvas.viewport().screenToGrid(WIDTH / 2.0, HEIGHT / 2.0);
        assertThat(centre.getX()).isGreaterThan(1200.0 / PIXELS);
    }

    @Test
    void movingOntoTheMapTellsTheDiagramsToolsOnceThatThePointerLeftThem() {
        AtomicInteger exited = new AtomicInteger();
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent event) {
                exited.incrementAndGet();
            }
        });
        Rectangle map = handle(MinimapHandle.class).area();

        mouse(MouseEvent.MOUSE_MOVED, map.x - 40, map.y - 40);
        mouse(MouseEvent.MOUSE_MOVED, map.x + 20, map.y + 30);
        mouse(MouseEvent.MOUSE_MOVED, map.x + 24, map.y + 34);

        assertThat(exited).hasValue(1);
    }

    @Test
    void escapeCancelsADragOfTheMapsBar() {
        MinimapHandle map = handle(MinimapHandle.class);
        Rectangle before = map.area();
        int barX = before.x + 20;
        int barY = before.y + 5;

        mouse(MouseEvent.MOUSE_PRESSED, barX, barY);
        mouse(MouseEvent.MOUSE_DRAGGED, barX - 200, barY - 100);
        assertThat(map.area()).isNotEqualTo(before);
        canvas.processKeyEvent(new KeyEvent(canvas, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
        mouse(MouseEvent.MOUSE_RELEASED, barX - 200, barY - 100);

        assertThat(map.area()).isEqualTo(before);
    }

    @Test
    void theArrowsAndTheMapAreOnlyOnTheScreenNeverInACapture() {
        BufferedImage printed = image(true);
        preferences.setShowMinimap(false);
        BufferedImage without = image(true);
        BufferedImage onScreenWithout = image(false);
        preferences.setShowMinimap(true);

        assertThat(sameImage(printed, without)).isTrue();
        assertThat(sameImage(image(false), onScreenWithout)).isFalse();
        assertThat(sameImage(image(true), without)).isTrue();
    }

    private BufferedImage image(boolean printing) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        if (printing) {
            canvas.printAll(graphics);
        } else {
            canvas.paint(graphics);
        }
        graphics.dispose();
        return image;
    }

    private static boolean sameImage(BufferedImage first, BufferedImage second) {
        for (int x = 0; x < first.getWidth(); x++) {
            for (int y = 0; y < first.getHeight(); y++) {
                if (first.getRGB(x, y) != second.getRGB(x, y)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void theSwitchOffTakesBothHandlesAwayAndOnBringsThemBack() {
        preferences.setShowMinimap(false);
        assertThat(canvas.edgeHandles()).isEmpty();

        preferences.setShowMinimap(true);
        assertThat(canvas.edgeHandles()).hasSize(2);
    }

    @Test
    void aDiagramThatFitsShowsNothing() {
        canvas.zoomToFit();

        assertThat(handle(EdgeArrowsHandle.class).hitArea(canvas.getSize()).getBounds().isEmpty()).isTrue();
        assertThat(handle(MinimapHandle.class).area().isEmpty()).isTrue();
    }

    @Test
    void uninstallingTakesTheHandlesAndTheListenerAway() {
        uninstall.run();

        assertThat(canvas.edgeHandles()).isEmpty();
        preferences.setShowMinimap(false);
        preferences.setShowMinimap(true);
        assertThat(canvas.edgeHandles()).isEmpty();
        uninstall = () -> { };
    }
}
