package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.pixels.OutOfRange;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.core.pixels.PixelRows;

import java.util.HashMap;
import java.util.Map;

/** A pixel screen for the tests: its parameters, an image written pixel by pixel and the states it publishes. */
public final class PixelScreens {

    private final Map<String, Object> parameters;
    private final ComponentType type;
    private final PixelRows rows;
    private final long owner;
    private final int width;
    private final int height;
    private long version;

    private PixelScreens(long owner, Map<String, Object> parameters) {
        this.owner = owner;
        this.type = StandardComponentTypes.registry().require(StandardComponentTypes.PIXEL_SCREEN)
                .specializedFor(parameters);
        this.parameters = type.resolveParameters(parameters);
        this.width = (Integer) this.parameters.get(PixelScreenTypes.WIDTH);
        this.height = (Integer) this.parameters.get(PixelScreenTypes.HEIGHT);
        this.rows = new PixelRows(width, height, format().bits());
    }

    /** A screen of {@code width} × {@code height}, {@code bits} per pixel, {@code scale} pixels in a grid unit. */
    public static PixelScreens of(int width, int height, int bits, int scale, Object... namesAndValues) {
        Map<String, Object> parameters = new HashMap<>(Map.of(PixelScreenTypes.WIDTH, width, PixelScreenTypes.HEIGHT,
                height, PixelScreenTypes.BITS, String.valueOf(bits), PixelScreenTypes.SCALE, String.valueOf(scale)));
        for (int index = 0; index < namesAndValues.length; index += 2) {
            parameters.put((String) namesAndValues[index], namesAndValues[index + 1]);
        }
        return new PixelScreens(1, parameters);
    }

    public Map<String, Object> parameters() {
        return parameters;
    }

    public ComponentType type() {
        return type;
    }

    public PixelFormat format() {
        return PixelScreenTypes.format(parameters);
    }

    public PixelScreens write(int column, int row, int number) {
        rows.write(row, column, number, false);
        version++;
        return this;
    }

    public PixelScreens writeUnknown(int column, int row) {
        rows.write(row, column, 0, true);
        version++;
        return this;
    }

    /** Every pixel: {@code number} plus its column and its row, so rows and columns differ. */
    public PixelScreens fillFrom(int number) {
        int mask = (1 << format().bits()) - 1;
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                rows.write(row, column, number + column + row & mask, false);
            }
        }
        version++;
        return this;
    }

    public PixelScreenState state() {
        return state(0, 0, OutOfRange.NONE);
    }

    public PixelScreenState state(int cursorColumn, int cursorRow, OutOfRange outOfRange) {
        return noWrites(owner, version, rows, cursorColumn, cursorRow, outOfRange);
    }

    /** What a screen publishes, for a test that does not look at the count of writes. */
    public static PixelScreenState noWrites(long owner, long version, PixelRows rows, int cursorColumn, int cursorRow,
                                            OutOfRange outOfRange) {
        return new PixelScreenState(owner, version, rows.share(), cursorColumn, cursorRow, outOfRange, 0);
    }
}
