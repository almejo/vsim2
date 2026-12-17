package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ComponentShape;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;

import java.util.ArrayList;
import java.util.List;

/**
 * The box and the pins of a «Pantalla de píxeles», where the Terminal has its own (spec §3.1): D on the left edge, CLK,
 * WE and CLR on the bottom one. «En orden» adds INI after CLR; «Por coordenadas», X and Y under D, each as wide as the
 * size needs. The image's top left corner is at ({@link #IMAGE_LEFT}, {@link #IMAGE_TOP}).
 */
public final class PixelScreenPinout {

    static final int DATA = 0;
    static final int CLOCK = 1;
    static final int WRITE_ENABLE = 2;
    static final int CLEAR = 3;
    /** INI, only «en orden». */
    static final int HOME = 4;
    /** X, only «por coordenadas». */
    static final int COLUMN = 4;
    /** Y, only «por coordenadas». */
    static final int ROW = 5;

    /** Where the image starts, in grid units from the part's left edge. */
    public static final int IMAGE_LEFT = 1;
    /** Where the image starts, in grid units from the part's top edge. */
    public static final int IMAGE_TOP = 1;
    /** Grid units beside the image: the left margin and one on the right. */
    private static final int EXTRA_WIDTH = IMAGE_LEFT + 1;
    /** Grid units over and under the image: the top margin and room for the names of the bottom pins. */
    private static final int EXTRA_HEIGHT = IMAGE_TOP + 2;

    private static final int DATA_ROW = 3;
    private static final int COLUMN_ROW = 5;
    private static final int ROW_ROW = 7;
    private static final int HOME_COLUMN = 8;
    /** The last bottom pin, or the last left one, and room for its name. */
    private static final int MINIMUM_WIDTH = HOME_COLUMN + 2;
    private static final int MINIMUM_HEIGHT_IN_ORDER = DATA_ROW + 2;
    private static final int MINIMUM_HEIGHT_BY_COORDINATES = ROW_ROW + 2;

    private PixelScreenPinout() {
    }

    static ComponentShape shape(PixelScreenSettings settings, int pixelsPerUnit) {
        int minimumHeight = settings.byCoordinates() ? MINIMUM_HEIGHT_BY_COORDINATES : MINIMUM_HEIGHT_IN_ORDER;
        GridSize size = new GridSize(
                Math.max(MINIMUM_WIDTH, Math.ceilDiv(settings.width(), pixelsPerUnit) + EXTRA_WIDTH),
                Math.max(minimumHeight, Math.ceilDiv(settings.height(), pixelsPerUnit) + EXTRA_HEIGHT));
        List<PinSpec> pins = new ArrayList<>(List.of(
                PinSpec.input("D", 0, DATA_ROW, settings.bits() * settings.pixelsPerWrite()),
                PinSpec.input("CLK", TerminalPinout.CLOCK_COLUMN, size.height()),
                PinSpec.input("WE", TerminalPinout.WRITE_ENABLE_COLUMN, size.height()),
                PinSpec.input("CLR", TerminalPinout.CLEAR_COLUMN, size.height())));
        if (settings.byCoordinates()) {
            pins.add(PinSpec.input("X", 0, COLUMN_ROW, bitsToCount(settings.width())));
            pins.add(PinSpec.input("Y", 0, ROW_ROW, bitsToCount(settings.height())));
        } else {
            pins.add(PinSpec.input("INI", HOME_COLUMN, size.height()));
        }
        return new ComponentShape(size, pins);
    }

    /** The bits to write any number from 0 to {@code count} − 1. */
    private static int bitsToCount(int count) {
        return Integer.SIZE - Integer.numberOfLeadingZeros(count - 1);
    }
}
