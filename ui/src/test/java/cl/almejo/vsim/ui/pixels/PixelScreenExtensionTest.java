package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelRows;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.paint.Appearance;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;
import cl.almejo.vsim.ui.paint.PixelScreenLayout;
import cl.almejo.vsim.ui.paint.PixelScreens;
import cl.almejo.vsim.ui.window.EditorServices;
import cl.almejo.vsim.ui.window.EditorView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static cl.almejo.vsim.ui.UiTestSupport.NO_WINDOW;
import static cl.almejo.vsim.ui.UiTestSupport.place;
import static org.assertj.core.api.Assertions.assertThat;

/** The tooltips of a pixel and of the mark, asked of the real canvas of an editor (spec §3.4). */
class PixelScreenExtensionTest {

    private final OpenDocument document = OpenDocument.createEmpty(StandardComponentTypes.registry());
    private EditorView view;
    private Runnable uninstall;

    @AfterEach
    void close() {
        if (uninstall != null) {
            uninstall.run();
        }
        if (view != null) {
            view.dispose();
        }
        document.close();
    }

    private CircuitCanvas canvasWith(SimulationSnapshot snapshot) {
        EditorServices services = new EditorServices(PainterRegistry.standard(), new Appearance(ColorScheme.LIGHT),
                AppPreferences.inMemory(), new ComponentLibrary(), List.of());
        view = new EditorView(document, services, NO_WINDOW);
        uninstall = new PixelScreenExtension(opened -> snapshot).install(view);
        view.canvas().setSize(800, 600);
        return view.canvas();
    }

    private static String tipAt(CircuitCanvas canvas, Point2D grid) {
        Point2D screen = canvas.viewport().gridToScreen(grid.getX(), grid.getY());
        return canvas.getToolTipText(new MouseEvent(canvas, MouseEvent.MOUSE_MOVED, 0, 0, (int) screen.getX(),
                (int) screen.getY(), 0, false));
    }

    private static Point2D find(Predicate<Point2D> wanted) {
        for (double y = -10; y < 60; y += 0.125) {
            for (double x = -10; x < 60; x += 0.125) {
                if (wanted.test(new Point2D.Double(x, y))) {
                    return new Point2D.Double(x, y);
                }
            }
        }
        throw new AssertionError("no such point");
    }

    @Test
    void theCanvasSaysWhatThePixelAndTheMarkUnderTheMouseAre() {
        Component part = place(document, StandardComponentTypes.PIXEL_SCREEN, 0, 0,
                Map.of(PixelScreenTypes.WIDTH, 16, PixelScreenTypes.HEIGHT, 8));
        PixelRows rows = new PixelRows(16, 8, 1);
        rows.write(3, 4, 1, false);
        PixelScreenState state = PixelScreens.noWrites(1, 1, rows, 0, 0, new OutOfRange(2, 99, 7));
        CircuitCanvas canvas = canvasWith(new SimulationSnapshot(0, 0, 0, true, Map.of(),
                Map.of(part.id().value(), state), List.of(), Optional.empty()));
        ComponentType type = document.registry().typeOf(part);
        double zoom = canvas.viewport().pixelsPerUnit();

        Point2D onPixel = find(point -> PixelScreenLayout.pixelAt(type, part, point)
                .equals(Optional.of(new PixelScreenLayout.Pixel(4, 3)))
                && !PixelScreenLayout.isOnOutsideMark(type, part, state, point, zoom));
        Point2D onMark = find(point -> PixelScreenLayout.isOnOutsideMark(type, part, state, point, zoom));

        assertThat(tipAt(canvas, onPixel)).isEqualTo("Columna 4, fila 3 · número 1 · color #FFFFFF");
        assertThat(tipAt(canvas, onMark)).isEqualTo("2 puntos fuera de la pantalla; el último, X = 99, Y = 7");
        assertThat(tipAt(canvas, new Point2D.Double(-8, -8))).isNull();
    }

    @Test
    void takingTheExtensionOutTakesTheTooltipOut() {
        Component part = place(document, StandardComponentTypes.PIXEL_SCREEN, 0, 0, Map.of());
        PixelScreenState state = PixelScreens.noWrites(1, 1, new PixelRows(32, 32, 1), 0, 0, OutOfRange.NONE);
        CircuitCanvas canvas = canvasWith(new SimulationSnapshot(0, 0, 0, true, Map.of(),
                Map.of(part.id().value(), state), List.of(), Optional.empty()));
        ComponentType type = document.registry().typeOf(part);
        Point2D onPixel = find(point -> PixelScreenLayout.pixelAt(type, part, point).isPresent());
        assertThat(tipAt(canvas, onPixel)).isNotNull();

        uninstall.run();
        uninstall = null;

        assertThat(tipAt(canvas, onPixel)).isNull();
    }
}
