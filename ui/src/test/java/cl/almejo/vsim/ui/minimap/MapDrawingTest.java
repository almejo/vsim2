package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.GridPoint;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class MapDrawingTest {

    @Test
    void wiresAreLeftOutUnderAScaleOfEightHundredthsOfTheCircuitAtOneHundredPercent() {
        double pixelsPerUnitAtTheThreshold = 0.08 * GridPoint.PIXELS_PER_UNIT;

        assertThat(MapDrawing.drawsWires(pixelsPerUnitAtTheThreshold)).isTrue();
        assertThat(MapDrawing.drawsWires(pixelsPerUnitAtTheThreshold * 0.99)).isFalse();
    }

    @Test
    void aFrameTitleThatFitsIsWrittenWhole() {
        assertThat(MapDrawing.fittedTitle("ALU", 120, metrics())).contains("ALU");
    }

    @Test
    void aFrameTitleIsStrippedOfItsOuterSpaces() {
        assertThat(MapDrawing.fittedTitle("  ALU ", 120, metrics())).contains("ALU");
    }

    @Test
    void aLongFrameTitleIsEllipsizedToTheFrameWidth() {
        FontMetrics metrics = metrics();

        Optional<String> title = MapDrawing.fittedTitle("Búsqueda y decodificación de instrucciones", 80, metrics);

        assertThat(title).isPresent();
        assertThat(title.orElseThrow()).startsWith("Bú").endsWith("…");
        assertThat(metrics.stringWidth(title.orElseThrow())).isLessThanOrEqualTo(80 - 2 * MapDrawing.TITLE_INSET);
    }

    @Test
    void aCutTitleNeverEndsInASpaceBeforeItsEllipsis() {
        Optional<String> title = MapDrawing.fittedTitle("Banco de registros", 62, metrics());

        assertThat(title).isPresent();
        assertThat(title.orElseThrow()).doesNotContain(" …").endsWith("…");
    }

    @Test
    void aFrameUnderFortyPixelsWideHasNoTitle() {
        assertThat(MapDrawing.fittedTitle("A", 39.9, metrics())).isEmpty();
    }

    @Test
    void aBlankTitleIsNoTitle() {
        assertThat(MapDrawing.fittedTitle("   ", 120, metrics())).isEmpty();
    }

    @Test
    void aTitleOfWhichOnlyTheEllipsisFitsIsNoTitle() {
        assertThat(MapDrawing.fittedTitle("Banco de registros", 40, hugeFontMetrics())).isEmpty();
    }

    private static FontMetrics metrics() {
        return metricsOf(new Font(Font.SANS_SERIF, Font.BOLD, 10));
    }

    /** A font so large that not even one letter and the ellipsis fit in the narrowest frame that has a title. */
    private static FontMetrics hugeFontMetrics() {
        return metricsOf(new Font(Font.SANS_SERIF, Font.BOLD, 60));
    }

    private static FontMetrics metricsOf(Font font) {
        Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        FontMetrics metrics = graphics.getFontMetrics(font);
        graphics.dispose();
        return metrics;
    }
}
