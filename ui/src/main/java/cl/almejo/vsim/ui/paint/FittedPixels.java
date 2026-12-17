package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.pixels.PixelImage;

import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.util.Arrays;
import java.util.BitSet;

/**
 * The picture of a pixel screen at one size in device pixels, averaged from the one of a point per pixel
 * ({@link AxisAverage}). Only the rows a changed row of the image reaches are worked out again. An unknown pixel is a
 * hole of at least {@link #SMALLEST_HOLE} points a side, over its neighbours if need be: enough for a hatch to be seen
 * as one however small the pixels are.
 */
final class FittedPixels {

    /** A whole period of the finest hatch ({@link PixelScreenPicture}). */
    static final int SMALLEST_HOLE = 4;
    private static final int CHANNELS = 3;
    private static final int CHANNEL_BITS = 8;
    private static final int FULL = 0xFF;
    private static final int OPAQUE = 0xFF000000;
    /** The averaged channels carry the weights of both axes: eight bits each. */
    private static final int BOTH_WEIGHTS_BITS = 16;

    private final BufferedImage source;
    private final BufferedImage picture;
    private final AxisAverage across;
    private final AxisAverage down;
    private final Object[] shownRows;
    /** The points each row of the image leaves as a hole, null where nothing is unknown. */
    private final BitSet[] holes;
    private int rowsWithHoles;

    private final int[] sourceLine;
    /** {@link #averagedRow} of the source averaged across: red, green and blue of each point, times the weight. */
    private final int[] averagedLine;
    private int averagedRow = -1;
    private final int[] sums;
    /** The row being worked out, and the row of the source it repeats whole, −1 when it is of none or has holes. */
    private final int[] points;
    private int repeatedRow = -1;

    FittedPixels(BufferedImage source, int columns, int rows) {
        this.source = source;
        picture = new BufferedImage(columns, rows, BufferedImage.TYPE_INT_ARGB_PRE);
        across = new AxisAverage(source.getWidth(), columns);
        down = new AxisAverage(source.getHeight(), rows);
        shownRows = new Object[source.getHeight()];
        holes = new BitSet[source.getHeight()];
        sourceLine = new int[source.getWidth()];
        averagedLine = new int[CHANNELS * columns];
        sums = new int[CHANNELS * columns];
        points = new int[columns];
    }

    boolean isFor(BufferedImage otherSource, int columns, int rows) {
        return source == otherSource && picture.getWidth() == columns && picture.getHeight() == rows;
    }

    BufferedImage picture() {
        return picture;
    }

    /** Brings the picture to {@code image}, which the source already shows; how many rows of points it took. */
    int show(PixelImage image) {
        averagedRow = -1;
        repeatedRow = -1;
        BitSet stale = new BitSet(picture.getHeight());
        for (int row = 0; row < shownRows.length; row++) {
            Object identity = image.rowIdentity(row);
            if (identity != shownRows[row]) {
                shownRows[row] = identity;
                BitSet before = holes[row];
                holes[row] = holesOf(image, row);
                rowsWithHoles += (holes[row] == null ? 0 : 1) - (before == null ? 0 : 1);
                Span reach = before == null && holes[row] == null
                        ? Span.covering(row, row + 1, shownRows.length, picture.getHeight())
                        : holeSpan(row, row + 1, shownRows.length, picture.getHeight());
                stale.set(reach.from(), reach.to());
            }
        }
        for (int row = stale.nextSetBit(0); row >= 0; row = stale.nextSetBit(row + 1)) {
            average(row);
            punchHoles(row);
            picture.getRaster().setDataElements(0, row, points.length, 1, points);
        }
        return stale.cardinality();
    }

    /** The points {@code from} (included) to {@code to} (not included) of one side. */
    private record Span(int from, int to) {

        /** The points that touch the pixels {@code first} to {@code end} of {@code pixels} shown in {@code points}. */
        static Span covering(int first, int end, int pixels, int points) {
            return new Span(first * points / pixels, Math.ceilDiv(end * points, pixels));
        }
    }

    /** {@link Span#covering}, grown about its middle to {@link #SMALLEST_HOLE} points, inside the picture. */
    private static Span holeSpan(int first, int end, int pixels, int points) {
        Span exact = Span.covering(first, end, pixels, points);
        int missing = SMALLEST_HOLE - (exact.to() - exact.from());
        if (missing <= 0) {
            return exact;
        }
        int from = Math.clamp(exact.from() - missing / 2, 0, Math.max(0, points - SMALLEST_HOLE));
        return new Span(from, Math.min(points, from + SMALLEST_HOLE));
    }

    private BitSet holesOf(PixelImage image, int row) {
        BitSet found = null;
        int column = 0;
        while (column < image.width()) {
            if (!image.unknown(column, row)) {
                column++;
                continue;
            }
            int start = column;
            while (column < image.width() && image.unknown(column, row)) {
                column++;
            }
            found = found == null ? new BitSet(points.length) : found;
            Span span = holeSpan(start, column, image.width(), points.length);
            found.set(span.from(), span.to());
        }
        return found;
    }

    /** Works out {@link #points}, the row {@code row} of the picture without its holes. */
    private void average(int row) {
        int first = down.first(row);
        int count = down.count(row);
        if (count == 1 && repeatedRow == first) {
            return; // an enlarged picture repeats its rows
        }
        repeatedRow = count == 1 && rowsWithHoles == 0 ? first : -1;
        if (count == 1 && across.isSharp()) {
            source.getRaster().getDataElements(0, first, sourceLine.length, 1, sourceLine);
            Arrays.setAll(points, point -> OPAQUE | sourceLine[across.first(point)]);
            return;
        }
        Arrays.fill(sums, 0);
        for (int index = 0; index < count; index++) {
            averageAcross(first + index);
            int weight = down.weight(row, index);
            for (int channel = 0; channel < sums.length; channel++) {
                sums[channel] += averagedLine[channel] * weight;
            }
        }
        for (int point = 0, channel = 0; point < points.length; point++, channel += CHANNELS) {
            points[point] = OPAQUE | rounded(sums[channel]) << 2 * CHANNEL_BITS
                    | rounded(sums[channel + 1]) << CHANNEL_BITS | rounded(sums[channel + 2]);
        }
    }

    private static int rounded(int weighted) {
        return weighted + (1 << BOTH_WEIGHTS_BITS - 1) >>> BOTH_WEIGHTS_BITS;
    }

    private void averageAcross(int row) {
        if (row == averagedRow) {
            return;
        }
        averagedRow = row;
        WritableRaster pixels = source.getRaster();
        pixels.getDataElements(0, row, sourceLine.length, 1, sourceLine);
        for (int point = 0, channel = 0; point < points.length; point++, channel += CHANNELS) {
            int red = 0;
            int green = 0;
            int blue = 0;
            int first = across.first(point);
            for (int index = across.count(point) - 1; index >= 0; index--) {
                int color = sourceLine[first + index];
                int weight = across.weight(point, index);
                red += (color >>> 2 * CHANNEL_BITS & FULL) * weight;
                green += (color >>> CHANNEL_BITS & FULL) * weight;
                blue += (color & FULL) * weight;
            }
            averagedLine[channel] = red;
            averagedLine[channel + 1] = green;
            averagedLine[channel + 2] = blue;
        }
    }

    private void punchHoles(int row) {
        if (rowsWithHoles == 0) {
            return;
        }
        // a hole reaches SMALLEST_HOLE points at most beyond its pixels
        Span near = Span.covering(Math.max(0, row - SMALLEST_HOLE), Math.min(picture.getHeight(),
                row + SMALLEST_HOLE + 1), picture.getHeight(), shownRows.length);
        for (int pixel = near.from(); pixel < near.to(); pixel++) {
            if (holes[pixel] == null) {
                continue;
            }
            Span reach = holeSpan(pixel, pixel + 1, shownRows.length, picture.getHeight());
            if (row >= reach.from() && row < reach.to()) {
                holes[pixel].stream().forEach(point -> points[point] = 0);
            }
        }
    }
}
