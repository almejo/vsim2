package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.core.pixels.PixelRows;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.PixelScreenLayout;
import cl.almejo.vsim.ui.paint.PixelScreens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.geom.Point2D;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** What a pixel and the mark of the points outside say when the mouse rests on them (spec §3.4). */
class PixelScreenToolTipsTest {

    private static final double ZOOM = 16;

    private final CircuitDocument document = new CircuitDocument();
    private final cl.almejo.vsim.core.component.ComponentTypeRegistry registry = StandardComponentTypes.registry();

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static PixelScreenState state(PixelRows rows, OutOfRange outside) {
        return PixelScreens.noWrites(1, 1, rows, 0, 0, outside);
    }

    private static PixelFormat greys(int bits) {
        return PixelScreenTypes.format(Map.of(PixelScreenTypes.BITS, String.valueOf(bits),
                PixelScreenTypes.PALETTE, PixelScreenTypes.PALETTE_GREYS));
    }

    @Test
    void aPixelSaysItsColumnItsRowItsNumberAndItsColour() {
        PixelRows rows = new PixelRows(16, 8, 4);
        rows.write(2, 5, 9, false);
        PixelFormat format = PixelScreenTypes.format(Map.of(PixelScreenTypes.BITS, "4",
                PixelScreenTypes.PALETTE, PixelScreenTypes.PALETTE_COLORS));

        assertThat(PixelScreenToolTips.pixel(state(rows, OutOfRange.NONE), format, 5, 2))
                .isEqualTo(String.format("Columna 5, fila 2 · número 9 · color #%06X", format.colorOf(9)));
    }

    @Test
    void aPixelWrittenWithZOrInConflictIsSinDefinir() {
        PixelRows rows = new PixelRows(16, 8, 1);
        rows.write(0, 3, 1, true);

        assertThat(PixelScreenToolTips.pixel(state(rows, OutOfRange.NONE), greys(1), 3, 0))
                .isEqualTo("Columna 3, fila 0 · sin definir");
    }

    @Test
    void aManyBitsNumberIsAlsoShownInHexadecimal() {
        PixelRows rows = new PixelRows(16, 8, 16);
        rows.write(0, 0, 0xF800, false);

        assertThat(PixelScreenToolTips.pixel(state(rows, OutOfRange.NONE), greys(16), 0, 0))
                .isEqualTo("Columna 0, fila 0 · número 63488 (0xF800) · color #FF0000");
    }

    @Test
    void theTextsAreInBothLanguages() {
        PixelRows rows = new PixelRows(16, 8, 1);
        rows.write(0, 3, 1, true);
        Messages.initialize(Locale.ENGLISH);

        assertThat(PixelScreenToolTips.pixel(state(rows, OutOfRange.NONE), greys(1), 3, 0))
                .isEqualTo("Column 3, row 0 · undefined");
        assertThat(PixelScreenToolTips.pixel(state(rows, OutOfRange.NONE), greys(1), 4, 1))
                .isEqualTo("Column 4, row 1 · number 0 · color #000000");
        assertThat(PixelScreenToolTips.outside(new OutOfRange(1, 200, 10)))
                .isEqualTo("1 point outside the screen; the last one, X = 200, Y = 10");
        assertThat(PixelScreenToolTips.outside(new OutOfRange(3, 200, 10)))
                .isEqualTo("3 points outside the screen; the last one, X = 200, Y = 10");
    }

    @Test
    void theMarkCountsInTheSingularAndThePlural() {
        assertThat(PixelScreenToolTips.outside(new OutOfRange(1, 200, 10)))
                .isEqualTo("1 punto fuera de la pantalla; el último, X = 200, Y = 10");
        assertThat(PixelScreenToolTips.outside(new OutOfRange(3, 200, 10)))
                .isEqualTo("3 puntos fuera de la pantalla; el último, X = 200, Y = 10");
    }

    @Test
    void anUnknownCoordinateIsSinDefinir() {
        assertThat(PixelScreenToolTips.outside(new OutOfRange(2, OutOfRange.UNKNOWN, 10)))
                .isEqualTo("2 puntos fuera de la pantalla; el último, X = sin definir, Y = 10");
        assertThat(PixelScreenToolTips.outside(new OutOfRange(1, 4, OutOfRange.UNKNOWN)))
                .isEqualTo("1 punto fuera de la pantalla; el último, X = 4, Y = sin definir");
    }

    private Component place() {
        ComponentType type = registry.require(StandardComponentTypes.PIXEL_SCREEN);
        Component component = type.newComponent(document.newComponentId(), new GridPoint(2, 2), Rotation.R0,
                Map.of(PixelScreenTypes.WIDTH, 16, PixelScreenTypes.HEIGHT, 8), "");
        document.add(component);
        return component;
    }

    private SimulationSnapshot running(Component part, PixelScreenState state) {
        return new SimulationSnapshot(0, 0, 0, true, Map.of(), Map.of(part.id().value(), state), List.of(),
                Optional.empty());
    }

    /** A point of the grid, found by scanning the layout, where {@code wanted} holds. */
    private Point2D find(Component part, java.util.function.Predicate<Point2D> wanted) {
        for (double y = 0; y < 40; y += 0.25) {
            for (double x = 0; x < 40; x += 0.25) {
                Point2D point = new Point2D.Double(x, y);
                if (wanted.test(point)) {
                    return point;
                }
            }
        }
        throw new AssertionError("no such point");
    }

    @Test
    void underThePointerThePixelAnswersAndOutsideTheImageNothingDoes() {
        Component part = place();
        ComponentType type = registry.typeOf(part);
        PixelRows rows = new PixelRows(16, 8, 1);
        rows.write(3, 4, 1, false);
        SimulationSnapshot snapshot = running(part, state(rows, OutOfRange.NONE));
        Point2D onPixel = find(part, point -> PixelScreenLayout.pixelAt(type, part, point)
                .equals(Optional.of(new PixelScreenLayout.Pixel(4, 3))));
        Point2D away = new Point2D.Double(100, 100);

        assertThat(PixelScreenToolTips.at(document, registry, snapshot, onPixel, ZOOM))
                .hasValue("Columna 4, fila 3 · número 1 · color #FFFFFF");
        assertThat(PixelScreenToolTips.at(document, registry, snapshot, away, ZOOM)).isEmpty();
    }

    @Test
    void theMarkWinsOverThePixelBelowIt() {
        Component part = place();
        ComponentType type = registry.typeOf(part);
        OutOfRange outside = new OutOfRange(3, 200, 10);
        PixelScreenState state = state(new PixelRows(16, 8, 1), outside);
        SimulationSnapshot snapshot = running(part, state);
        Point2D onMark = find(part, point -> PixelScreenLayout.isOnOutsideMark(type, part, state, point, ZOOM));

        assertThat(PixelScreenToolTips.at(document, registry, snapshot, onMark, ZOOM))
                .hasValue("3 puntos fuera de la pantalla; el último, X = 200, Y = 10");
    }

    /** A point of the grid where {@code part} has its last pixel. */
    private Point2D onTheLastPixelOf(Component part) {
        return find(part, point -> PixelScreenLayout.pixelAt(registry.typeOf(part), part, point)
                .equals(Optional.of(new PixelScreenLayout.Pixel(15, 7))));
    }

    @Test
    void anImagePublishedBeforeTheScreenGrewSaysNothing() {
        Component part = place();
        SimulationSnapshot before = running(part, state(new PixelRows(8, 8, 1), OutOfRange.NONE));

        assertThat(PixelScreenToolTips.at(document, registry, before, onTheLastPixelOf(part), ZOOM)).isEmpty();
    }

    @Test
    void aNumberPublishedBeforeTheBitsWereFewerIsReadAsItIsDrawn() {
        Component part = place();
        PixelRows rows = new PixelRows(16, 8, 4);
        rows.write(7, 15, 13, false);

        assertThat(PixelScreenToolTips.at(document, registry, running(part, state(rows, OutOfRange.NONE)),
                onTheLastPixelOf(part), ZOOM)).hasValue("Columna 15, fila 7 · número 1 · color #FFFFFF");
    }

    @Test
    void withoutASimulationThereIsNothingToSay() {
        Component part = place();
        ComponentType type = registry.typeOf(part);
        Point2D onPixel = find(part, point -> PixelScreenLayout.pixelAt(type, part, point).isPresent());

        assertThat(PixelScreenToolTips.at(document, registry, SimulationSnapshot.EMPTY, onPixel, ZOOM)).isEmpty();
    }
}
