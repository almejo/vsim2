package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.TerminalTypes;
import cl.almejo.vsim.core.terminal.TerminalFontSize;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The letters of a Terminal fill their cells at any zoom, also when the screen was first painted from far away, where
 * Java rounds a letter's width to whole pixels.
 */
class TerminalLetterWidthTest {

    private static final double[] ZOOMS_FROM_FAR_TO_NEAR = {0.05, 0.1, 0.33, 1, 1.56, 4};
    private static final int MEASURED_ZOOM = 8;
    private static final int ROWS = 4;
    private static final int COLUMNS = 20;

    /** The fonts other tests fitted would hide what a first paint from far away leaves. */
    @BeforeEach
    void startWithNoFittedFonts() {
        TerminalFonts.forgetFittedFonts();
    }

    // The last value: the least share of the cell the ink of an «M» covers. VT323 is a narrow letter.
    @ParameterizedTest
    @CsvSource({
            "plex, small, 0.65", "plex, normal, 0.65", "plex, large, 0.65",
            "vt323, small, 0.55", "vt323, normal, 0.55", "vt323, large, 0.55",
            "system, small, 0.65", "system, normal, 0.65", "system, large, 0.65"})
    void theLettersFillTheirCellsAfterAPaintFromFarAway(String font, String size, double leastShare) {
        Map<String, Object> parameters = Map.of(TerminalTypes.ROWS, ROWS, TerminalTypes.COLUMNS, COLUMNS,
                TerminalTypes.FONT, font, TerminalTypes.FONT_SIZE, size);
        Map<String, Object> resolved = StandardComponentTypes.registry().require(StandardComponentTypes.TERMINAL)
                .specializedFor(parameters).resolveParameters(parameters);
        TerminalFontSize fontSize = TerminalTypes.fontSize(resolved);

        for (double zoom : ZOOMS_FROM_FAR_TO_NEAR) {
            draw(resolved, fontSize, zoom);
        }

        double share = inkWidth(draw(resolved, fontSize, MEASURED_ZOOM)) / (fontSize.cellWidth() * MEASURED_ZOOM);
        assertThat(share).as("the width of an M over the width of its cell").isBetween(leastShare, 1.0);
    }

    private static BufferedImage draw(Map<String, Object> resolved, TerminalFontSize size, double zoom) {
        double width = COLUMNS * size.cellWidth();
        double height = ROWS * size.cellHeight();
        BufferedImage image = PaintersTest.blankImage((int) Math.ceil(width * zoom), (int) Math.ceil(height * zoom));
        Graphics2D graphics = image.createGraphics();
        graphics.scale(zoom, zoom);
        TerminalPainter.paintScreen(graphics, new Rectangle2D.Double(0, 0, width, height),
                TerminalPainterTest.screenWith(" M").frame(), resolved, PaintersTest.SCHEME);
        graphics.dispose();
        return image;
    }

    /** The columns of pixels the only letter on the first row covers, the cursor's cell left out. */
    private static double inkWidth(BufferedImage image) {
        Color background = new Color(image.getRGB(0, 0));
        int cellWidth = image.getWidth() / COLUMNS;
        int first = Integer.MAX_VALUE;
        int last = -1;
        for (int x = 0; x < 2 * cellWidth; x++) {
            for (int y = 0; y < image.getHeight() / ROWS; y++) {
                if (image.getRGB(x, y) != background.getRGB()) {
                    first = Math.min(first, x);
                    last = Math.max(last, x);
                }
            }
        }
        return last - first + 1.0;
    }
}
