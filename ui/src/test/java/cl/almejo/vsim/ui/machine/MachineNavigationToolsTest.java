package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.document.StickyColor;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineNote;
import cl.almejo.vsim.core.machine.MachineText;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.search.SearchField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.Action;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static cl.almejo.vsim.ui.UiTestSupport.perform;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Buscar, Lupa, the zoom tool and «Zoom a la selección» on a machine's diagram: they are enabled in the machine's tab
 * and act on the diagram, never on the hidden pins-only body.
 */
class MachineNavigationToolsTest {

    @TempDir
    Path directory;

    private MachineViewFixture fixture;

    @BeforeEach
    void open() {
        fixture = new MachineViewFixture(directory);
    }

    @AfterEach
    void close() {
        fixture.close();
    }

    private Action action(String id) {
        return switch (id) {
            case "view.zoomTool" -> fixture.view.actions().zoomTool(); // a canvas key, not in the shortcut actions
            case "view.zoomToSelection" -> fixture.view.actions().zoomToSelection();
            default -> fixture.view.shortcutActions().get(id);
        };
    }

    private StateMachine machine() {
        return fixture.canvas.machine().orElseThrow();
    }

    private void mouse(int id, Point2D point, int modifiers, int button) {
        fixture.canvas.dispatchEvent(new MouseEvent(fixture.canvas, id, 0, modifiers, (int) Math.round(point.getX()),
                (int) Math.round(point.getY()), 1, false, button));
    }

    private void drag(Point2D from, Point2D to) {
        mouse(MouseEvent.MOUSE_MOVED, from, 0, MouseEvent.NOBUTTON);
        mouse(MouseEvent.MOUSE_PRESSED, from, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_DRAGGED, to, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_RELEASED, to, 0, MouseEvent.BUTTON1);
    }

    private SearchField searchField() {
        List<Component> pending = new ArrayList<>(List.of(fixture.view));
        while (!pending.isEmpty()) {
            Component component = pending.remove(0);
            if (component instanceof SearchField field) {
                return field;
            }
            if (component instanceof Container container) {
                pending.addAll(List.of(container.getComponents()));
            }
        }
        throw new AssertionError("the find bar is not in the view");
    }

    private void addNoteAndText() {
        fixture.canvas.edit(current -> current
                .withNotes(List.of(new MachineNote("n1", new DiagramPoint(0, 150), MachineNote.DEFAULT_WIDTH,
                        MachineNote.DEFAULT_HEIGHT, StickyColor.YELLOW, "recordar el reset")))
                .withTexts(List.of(new MachineText("x1", new DiagramPoint(200, 200), "titulo del detector"))));
    }

    private BufferedImage paintCanvas() {
        BufferedImage image = new BufferedImage(900, 600, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        fixture.canvas.paint(graphics);
        graphics.dispose();
        return image;
    }

    private static boolean sameImage(BufferedImage first, BufferedImage second) {
        for (int pixelY = 0; pixelY < first.getHeight(); pixelY++) {
            for (int pixelX = 0; pixelX < first.getWidth(); pixelX++) {
                if (first.getRGB(pixelX, pixelY) != second.getRGB(pixelX, pixelY)) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void theFindLensZoomToolAndZoomToSelectionAreEnabledInAMachineTab() {
        fixture.canvas.selection().selectState("s1");

        for (String id : List.of("edit.find", "edit.findNext", "edit.findPrevious", "view.lens", "view.zoomTool",
                "view.zoomToSelection")) {
            assertThat(action(id).isEnabled()).as(id).isTrue();
        }
    }

    @Test
    void findSelectsAStateByItsNameAndBringsItIntoView() {
        perform(action("edit.find"));

        searchField().setText("S2");

        assertThat(fixture.mode.selection().stateIds()).containsExactly("s2");
        assertThat(fixture.mode.selection().transitionIds()).isEmpty();
    }

    @Test
    void findStepsThroughTheArrowsWhoseConditionMatches() {
        perform(action("edit.find"));

        searchField().setText("x");
        Set<String> visited = new LinkedHashSet<>(fixture.mode.selection().transitionIds());
        for (int step = 0; step < 6; step++) {
            perform(action("edit.findNext"));
            visited.addAll(fixture.mode.selection().transitionIds());
        }

        assertThat(visited).containsExactlyInAnyOrder("t1", "t2", "t3", "t4");
    }

    @Test
    void findLooksInANoteAndInAFreeText() {
        addNoteAndText();
        perform(action("edit.find"));

        searchField().setText("reset");
        assertThat(fixture.mode.selection().noteIds()).containsExactly("n1");

        searchField().setText("titulo");
        assertThat(fixture.mode.selection().textIds()).containsExactly("x1");
    }

    @Test
    void findLooksInTheOutputsOfAState() {
        perform(action("edit.find"));

        searchField().setText("Z");

        assertThat(fixture.mode.selection().stateIds()).containsExactly("s2");
    }

    @Test
    void theZoomToolFramesARectangleOfTheDiagram() {
        double before = fixture.canvas.zoom();
        Point2D from = fixture.canvas.toScreen(new DiagramPoint(-40, -40));
        Point2D to = fixture.canvas.toScreen(new DiagramPoint(200, 40));

        perform(action("view.zoomTool"));
        drag(from, to);

        assertThat(fixture.canvas.zoom()).isGreaterThan(before);
        assertThat(machine().states().get(0).position()).isEqualTo(new DiagramPoint(0, 0)); // nothing was moved
        assertThat(fixture.mode.selection().isEmpty()).isTrue();
    }

    @Test
    void aClickWithTheZoomToolZoomsInAndShiftClickZoomsOut() {
        Point2D middle = new Point2D.Double(450, 300);
        double start = fixture.canvas.zoom();

        perform(action("view.zoomTool"));
        mouse(MouseEvent.MOUSE_PRESSED, middle, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_RELEASED, middle, 0, MouseEvent.BUTTON1);
        double zoomedIn = fixture.canvas.zoom();
        mouse(MouseEvent.MOUSE_PRESSED, middle, InputEvent.BUTTON1_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK,
                MouseEvent.BUTTON1);
        mouse(MouseEvent.MOUSE_RELEASED, middle, InputEvent.SHIFT_DOWN_MASK, MouseEvent.BUTTON1);

        assertThat(zoomedIn).isGreaterThan(start);
        assertThat(fixture.canvas.zoom()).isLessThan(zoomedIn);
    }

    @Test
    void zoomToSelectionFramesTheSelectedStates() {
        fixture.view.actions().refresh();
        assertThat(action("view.zoomToSelection").isEnabled()).isFalse(); // nothing selected
        fixture.canvas.selection().selectState("s2");
        assertThat(action("view.zoomToSelection").isEnabled()).isTrue();
        double before = fixture.canvas.zoom();

        perform(action("view.zoomToSelection"));

        assertThat(fixture.canvas.zoom()).isGreaterThan(before);
        Point2D centre = fixture.canvas.toScreen(new DiagramPoint(320, 0));
        assertThat(centre.getX()).isBetween(400.0, 500.0);
        assertThat(centre.getY()).isBetween(250.0, 350.0);
    }

    @Test
    void theLensMagnifiesTheDiagramAroundThePointer() {
        BufferedImage without = paintCanvas();
        Point2D pointer = fixture.canvas.toScreen(new DiagramPoint(0, 0));

        perform(action("view.lens"));
        mouse(MouseEvent.MOUSE_MOVED, pointer, 0, MouseEvent.NOBUTTON);
        BufferedImage with = paintCanvas();

        assertThat(sameImage(without, with)).isFalse();
        perform(action("view.lens"));
        assertThat(sameImage(without, paintCanvas())).isTrue();
    }
}
