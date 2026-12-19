package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.core.simulation.SimulationSnapshot;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.HexColor;
import cl.almejo.vsim.ui.paint.PixelScreenLayout;

import java.awt.geom.Point2D;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The tooltips of a pixel screen on the canvas (spec §3.4): a pixel says its column, its row, its number and its colour
 * ({@code Columna 4, fila 3 · número 1 · color #FFFFFF}; columns and rows count from 0, as X and Y do), and the mark of
 * the points written outside says how many and where the last one fell. Where each is on the part is
 * {@link PixelScreenLayout}'s; this class only says what is there.
 */
public final class PixelScreenToolTips {

    /** Numbers of more bits than this are also shown in hexadecimal. */
    private static final int DECIMAL_ONLY_BITS = 4;

    private PixelScreenToolTips() {
    }

    /** What the pixel at {@code column}, {@code row} of {@code state} is: «sin definir» when it is unknown. */
    public static String pixel(PixelScreenState state, PixelFormat format, int column, int row) {
        if (state.image().unknown(column, row)) {
            return Messages.format("pixelScreen.tooltip.unknown", String.valueOf(column), String.valueOf(row));
        }
        int number = state.image().number(column, row) & format.numberMask();
        String shown = format.bits() > DECIMAL_ONLY_BITS ? number + String.format(" (0x%04X)", number)
                : String.valueOf(number);
        return Messages.format("pixelScreen.tooltip.pixel", String.valueOf(column), String.valueOf(row), shown,
                HexColor.of(format.colorOf(number)));
    }

    /** «3 puntos fuera de la pantalla; el último, X = 200, Y = 10». */
    public static String outside(OutOfRange outOfRange) {
        String key = outOfRange.count() == 1 ? "pixelScreen.tooltip.outsideOne" : "pixelScreen.tooltip.outsideMany";
        return Messages.format(key, String.valueOf(outOfRange.count()), coordinate(outOfRange.lastX()),
                coordinate(outOfRange.lastY()));
    }

    private static String coordinate(int value) {
        return value == OutOfRange.UNKNOWN ? Messages.text("pixelScreen.tooltip.coordinateUnknown")
                : String.valueOf(value);
    }

    /**
     * The tooltip of the pixel screen (or the mark on it) under {@code gridPosition}, from the state {@code snapshot}
     * shows, at {@code pixelsPerGridUnit} of zoom; empty elsewhere and while nothing is simulated. The mark wins over
     * the pixel it covers.
     */
    public static Optional<String> at(CircuitDocument document, ComponentTypeRegistry registry,
                                      SimulationSnapshot snapshot, Point2D gridPosition, double pixelsPerGridUnit) {
        for (Component component : List.copyOf(document.components())) {
            if (!component.typeId().equals(StandardComponentTypes.PIXEL_SCREEN)
                    || !(snapshot.componentState(component.id().value()) instanceof PixelScreenState state)) {
                continue;
            }
            Optional<String> text = textOf(registry.typeOf(component), component, state, gridPosition,
                    pixelsPerGridUnit);
            if (text.isPresent()) {
                return text;
            }
        }
        return Optional.empty();
    }

    /** Nothing about the pixels of an image published before a change of size: they are not where the part has them. */
    private static Optional<String> textOf(ComponentType type, Component component, PixelScreenState state,
                                           Point2D gridPosition, double pixelsPerGridUnit) {
        if (PixelScreenLayout.isOnOutsideMark(type, component, state, gridPosition, pixelsPerGridUnit)) {
            return Optional.of(outside(state.outOfRange()));
        }
        Map<String, Object> resolved = type.resolveParameters(component.parameters());
        return PixelScreenLayout.shownState(state, resolved)
                .flatMap(shown -> PixelScreenLayout.pixelAt(type, component, gridPosition))
                .map(under -> pixel(state, PixelScreenTypes.format(resolved), under.column(), under.row()));
    }
}
