package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The drawing of the «Video Game Boy» (mockup 2026-12-21): the screen on or off, LY in large digits, the mode by its
 * name, the bar of the 154 lines, the last access and the next one, the DMA, the two lamps and the pins' names.
 */
class GameBoyVideoPainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType TYPE = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_VIDEO);

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<String> texts(VisibleState state, Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, TYPE, Map.of(), state, orientation).glyphRuns().stream()
                .map(GlyphRecordingGraphics.GlyphRun::text).toList();
    }

    private static List<String> texts(VisibleState state) {
        return texts(state, Orientation.UPRIGHT);
    }

    private static BufferedImage draw(VisibleState state, ColorScheme scheme) {
        int width = TYPE.size().width() * 8;
        int height = TYPE.size().height() * 8;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.background());
        graphics.fillRect(0, 0, width, height);
        PAINTERS.painterFor(TYPE.id()).paint(graphics, TYPE, Map.of(), state, scheme);
        graphics.dispose();
        return image;
    }

    private static boolean contains(BufferedImage image, Color color) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) == color.getRGB()) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void thePinsAreNamedWithTheirWidthsAndTheScreensGroupIsSaid() {
        assertThat(texts(VisibleState.NONE)).contains("Video Game Boy", "A[16]", "DI[8]", "DO[8]", "RD", "WR", "DMA",
                "D[16]", "WE", "INI", "INT[2]", "CLK", "RST", "pantalla");
    }

    @Test
    void theFaceSaysTheLineTheModeTheLastAccessAndTheNextOne() {
        List<String> shown = texts(GameBoyVideoSamples.readingLy());

        assertThat(shown).contains("pantalla encendida", "LY 087", "modo 0 · espera", "RD FF44 → 57",
                "sigue: línea 88", "DMA libre", "cuadro", "línea");
    }

    @Test
    void whileDrawingTheNextOneIsTheNextColumn() {
        List<String> shown = texts(GameBoyVideoSamples.after(3 * 114 + 31, GameBoyVideoEvent.of(
                GameBoyVideoEvent.Kind.PIXELS, 40, 0)));

        assertThat(shown).contains("LY 003", "modo 3 · dibuja", "escribe columna 40", "sigue: columna 48");
    }

    @Test
    void aDmaShowsItsProgressAndTheNextAddress() {
        List<String> shown = texts(GameBoyVideoSamples.copying());

        assertThat(shown).contains("DMA C059 → FE59", "DMA 90/160", "sigue: C05A").doesNotContain("DMA libre");
    }

    @Test
    void aScreenTurnedOffSaysSo() {
        List<String> shown = texts(GameBoyVideoSamples.off());

        assertThat(shown).contains("pantalla apagada", "LY 000", "modo 0 · apagada", "WR FF40 ← 00");
    }

    @Test
    void theFaceReadsUprightWhenThePartIsTurned() {
        assertThat(texts(GameBoyVideoSamples.readingLy(), Orientation.UPRIGHT.clockwise()))
                .contains("LY 087", "A[16]", "CLK");
    }

    @Test
    void theLineMarkAndTheLampsTakeTheirColoursFromTheSchemeAtPaintTime() {
        VisibleState frame = GameBoyVideoSamples.after(144 * 114 + 1, GameBoyVideoEvent.NONE);

        assertThat(contains(draw(frame, ColorScheme.LIGHT), ColorScheme.LIGHT.warning())).isTrue();
        assertThat(contains(draw(frame, ColorSchemes.DARK), ColorSchemes.DARK.warning())).isTrue();
        assertThat(contains(draw(frame, ColorSchemes.DARK), ColorScheme.LIGHT.warning())).isFalse();
    }

    @Test
    void inEnglishTheFaceSpeaksEnglish() {
        Messages.initialize(java.util.Locale.ENGLISH);

        assertThat(texts(GameBoyVideoSamples.readingLy())).contains("screen on", "LY 087", "next: line 88",
                "DMA idle");
    }
}
