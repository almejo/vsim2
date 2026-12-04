package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.KarnaughLayout;
import org.junit.jupiter.api.Test;

import java.awt.Canvas;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The corner of a Karnaugh map (the variable names and their diagonal) never touches the Gray codes around it. */
class MapHeadersTest {

    private static final int CELL = 44;
    private static final int MARGIN = 8;
    /** The text sizes of a 100 % and a 200 % interface (the dialogs' default font is 12 pt at 100 %). */
    private static final float[] SIZES = {12f, 24f};
    private static final String[][] NAMES = {
            {"Q1", "Q0,x"}, {"Q1", "x"}, {"A", "B"}, {"Q2,Q1", "Q0,x"}, {"Contador", "Entrada,Reloj"}};

    @Test
    void theCornerLabelsAreApartFromEachOtherAndFromEveryGrayCode() {
        for (float size : SIZES) {
            for (int inputs = KarnaughLayout.MINIMUM_INPUTS; inputs <= KarnaughLayout.MAXIMUM_INPUTS; inputs++) {
                for (String[] names : NAMES) {
                    check(size, KarnaughLayout.of(inputs), names[0], names[1]);
                }
            }
        }
    }

    private static void check(float size, KarnaughLayout layout, String rowVariables, String columnVariables) {
        Font base = new Font(Font.DIALOG, Font.PLAIN, 12).deriveFont(size);
        Canvas canvas = new Canvas();
        FontMetrics codes = canvas.getFontMetrics(base);
        FontMetrics names = canvas.getFontMetrics(base.deriveFont(Font.BOLD));
        MapHeaders headers = MapHeaders.of(codes, names, layout, columnVariables, rowVariables);
        Rectangle grid = new Rectangle(MARGIN + headers.leftSize(), MARGIN + headers.topSize(),
                layout.columns() * CELL, layout.rows() * CELL);
        String what = "size " + size + ", " + layout.inputCount() + " inputs, " + rowVariables + " / "
                + columnVariables;

        Rectangle columnLabel = headers.columnVariables(grid);
        Rectangle rowLabel = headers.rowVariables(grid);
        List<Rectangle> codeCells = new ArrayList<>();
        for (int column = 0; column < layout.columns(); column++) {
            codeCells.add(headers.columnCode(grid, CELL, column, layout.columnCodes().get(column)));
        }
        for (int row = 0; row < layout.rows(); row++) {
            codeCells.add(headers.rowCode(grid, CELL, row, layout.rowCodes().get(row)));
        }

        assertThat(columnLabel.intersects(rowLabel)).as("%s: the two labels", what).isFalse();
        for (Rectangle codeCell : codeCells) {
            assertThat(columnLabel.intersects(codeCell)).as("%s: %s over %s", what, columnLabel, codeCell).isFalse();
            assertThat(rowLabel.intersects(codeCell)).as("%s: %s over %s", what, rowLabel, codeCell).isFalse();
        }
        Rectangle room = new Rectangle(MARGIN, MARGIN, headers.leftSize(), headers.topSize());
        assertThat(room.contains(columnLabel)).as("%s: column label in its room", what).isTrue();
        assertThat(room.contains(rowLabel)).as("%s: row label in its room", what).isTrue();
        assertThat(grid.intersects(columnLabel) || grid.intersects(rowLabel)).as("%s: over the cells", what).isFalse();
    }
}
