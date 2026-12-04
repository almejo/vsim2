package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.KarnaughLayout;

import java.awt.FontMetrics;
import java.awt.Rectangle;
import java.awt.geom.Line2D;

/**
 * Where the headers of a Karnaugh map go, from the metrics of the fonts they are drawn with (so a bigger interface
 * gets bigger headers, never overlapping ones): the Gray codes right above the columns and left of the rows, and in
 * the corner above-left of the grid the column variables (above the diagonal, at the right) and the row variables
 * (below it, at the left). The rectangles returned are the text's own bounds; they are placed relative to the
 * {@code grid} rectangle (the area of all the cells) the caller gives.
 */
final class MapHeaders {

    private final FontMetrics codes;
    private final FontMetrics names;
    private final String columnVariables;
    private final String rowVariables;
    private final int pad;
    private final int cornerWidth;
    private final int cornerHeight;
    private final int rowCodesWidth;
    private final int columnCodesHeight;

    private MapHeaders(FontMetrics codes, FontMetrics names, KarnaughLayout layout, String columnVariables,
                       String rowVariables) {
        this.codes = codes;
        this.names = names;
        this.columnVariables = columnVariables;
        this.rowVariables = rowVariables;
        this.pad = Math.max(3, codes.getHeight() / 5);
        int widestRowCode = layout.rowCodes().stream().mapToInt(codes::stringWidth).max().orElse(0);
        this.rowCodesWidth = widestRowCode + 2 * pad;
        this.columnCodesHeight = codes.getHeight() + pad;
        int widest = Math.max(names.stringWidth(columnVariables), names.stringWidth(rowVariables));
        // twice the widest name: the diagonal then runs clear of both labels, whichever is longer
        this.cornerWidth = 2 * widest + 2 * pad;
        this.cornerHeight = 2 * names.getHeight() + 3 * pad;
    }

    static MapHeaders of(FontMetrics codes, FontMetrics names, KarnaughLayout layout, String columnVariables,
                         String rowVariables) {
        return new MapHeaders(codes, names, layout, columnVariables, rowVariables);
    }

    /** The room left of the grid: the corner, or the row codes if they are wider. */
    int leftSize() {
        return Math.max(cornerWidth, rowCodesWidth);
    }

    /** The room above the grid: the corner, or the column codes if they are taller. */
    int topSize() {
        return Math.max(cornerHeight, columnCodesHeight);
    }

    /** The bounds of the Gray code {@code text} over column {@code column}, centred over it. */
    Rectangle columnCode(Rectangle grid, int cell, int column, String text) {
        return centred(codes, text, new Rectangle(grid.x + column * cell, grid.y - columnCodesHeight, cell,
                columnCodesHeight - pad / 2));
    }

    /** The bounds of the Gray code {@code text} left of row {@code row}, centred beside it. */
    Rectangle rowCode(Rectangle grid, int cell, int row, String text) {
        return centred(codes, text, new Rectangle(grid.x - rowCodesWidth, grid.y + row * cell,
                rowCodesWidth - pad / 2, cell));
    }

    /** The bounds of the column variables' text: the corner's top right, against the grid's left edge. */
    Rectangle columnVariables(Rectangle grid) {
        return new Rectangle(grid.x - pad - names.stringWidth(columnVariables), grid.y - cornerHeight,
                names.stringWidth(columnVariables), names.getHeight());
    }

    /** The bounds of the row variables' text: the corner's bottom left, against the grid's top edge. */
    Rectangle rowVariables(Rectangle grid) {
        return new Rectangle(grid.x - cornerWidth, grid.y - pad - names.getHeight(),
                names.stringWidth(rowVariables), names.getHeight());
    }

    /** The diagonal of the corner, from its top left to the grid's top-left cell corner. */
    Line2D diagonal(Rectangle grid) {
        return new Line2D.Double(grid.x - cornerWidth, grid.y - cornerHeight, grid.x, grid.y);
    }

    private static Rectangle centred(FontMetrics metrics, String text, Rectangle area) {
        int width = metrics.stringWidth(text);
        int height = metrics.getHeight();
        return new Rectangle(area.x + (area.width - width) / 2, area.y + (area.height - height) / 2, width, height);
    }
}
