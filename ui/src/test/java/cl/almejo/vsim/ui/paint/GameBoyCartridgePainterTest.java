package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCartridgeState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyCartridge;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The drawing of the «Cartucho Game Boy» (mockup 2026-12-23): its outline, its label, its pins and its colours. */
class GameBoyCartridgePainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType TYPE = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_CARTRIDGE).specializedFor(Map.of());
    private static final Map<String, Object> FILE = Map.of(MemoryTypes.SOURCE, "juego.gb");

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<String> texts(VisibleState state, Map<String, Object> parameters, Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, TYPE, parameters, state, orientation).glyphRuns().stream()
                .map(GlyphRecordingGraphics.GlyphRun::text).toList();
    }

    private static BufferedImage draw(VisibleState state, ColorScheme scheme) {
        int width = TYPE.size().width() * 8;
        int height = TYPE.size().height() * 8;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.background());
        graphics.fillRect(0, 0, width, height);
        PAINTERS.painterFor(TYPE.id()).paint(graphics, TYPE, FILE, state, scheme);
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
    void theBodyIsAnUprightCartridgeWithANotchAtTheTopRightAndRoundedBottomCorners() {
        double width = TYPE.size().width() * 8;
        double height = TYPE.size().height() * 8;
        var outline = GameBoyCartridgeShape.outline(width, height);

        assertThat(height).isGreaterThan(width);
        assertThat(outline.contains(3, 3)).as("top left is square").isTrue();
        assertThat(outline.contains(width - 3, 3)).as("the notch").isFalse();
        assertThat(outline.contains(width - 3, 14)).as("below the notch").isTrue();
        assertThat(outline.contains(2, height - 2)).as("rounded bottom left").isFalse();
        assertThat(outline.contains(width - 2, height - 2)).as("rounded bottom right").isFalse();
        assertThat(outline.contains(width / 2, height - 2)).isTrue();
    }

    @Test
    void theLabelHoldsTheTitleTheControllerAndTheBanksNow() {
        List<String> shown = texts(GameBoyCartridgeSamples.busy(), FILE, Orientation.UPRIGHT);

        assertThat(shown).contains("TESTROM", "MBC1+RAM · ROM 64 KB · RAM 8 KB", "0000–3FFF", "banco 00",
                "4000–7FFF", "banco 03", "A000–BFFF", "RAM habilitada · banco 0", "WR 0000 ← 0A", "juego.gb");
    }

    @Test
    void modeOneOfAnMbc1ShowsItsSecondRegisterOnTheFixedBank() {
        GameBoyCartridgeState state = GameBoyCartridgeSamples.after(GameBoyCartridgeSamples.image("MODO", 0x01, 0),
                GameBoyCartridge.Choice.HEADER, 0x4000, 0x01, 0x6000, 0x01);

        List<String> shown = texts(state, FILE, Orientation.UPRIGHT);

        assertThat(shown).contains("modo", "1 avanzado");
        assertThat(texts(GameBoyCartridgeSamples.resting(), FILE, Orientation.UPRIGHT)).contains("0 simple",
                "RAM apagada", "sin escrituras todavía");
    }

    @Test
    void withoutAnImageOrAFileItSaysSo() {
        GameBoyCartridgeState empty = GameBoyCartridgeSamples.withNotes(GameBoyCartridgeSamples.after(new byte[0],
                GameBoyCartridge.Choice.HEADER), false, false, false, true);

        List<String> shown = texts(empty, Map.of(), Orientation.UPRIGHT);

        assertThat(shown).contains("sin archivo");
        assertThat(shown).anyMatch(text -> text.contains("sin imagen"));
    }

    @Test
    void anUntitledImageSaysSoAndAPartNobodySimulatesShowsAnEmptyCartridge() {
        assertThat(texts(VisibleState.NONE, Map.of(), Orientation.UPRIGHT)).contains("Cartucho Game Boy",
                "sin archivo");
    }

    @Test
    void thePinsAreNamedWithTheirWidthsInEveryTurn() {
        for (Orientation orientation : Orientation.all().stream().filter(candidate -> !candidate.mirrored())
                .toList()) {
            assertThat(texts(VisibleState.NONE, Map.of(), orientation)).as(orientation.toString()).contains("CLK",
                    "RST", "A[16]", "DI[8]", "RD", "WR", "DO[8]");
        }
    }

    @Test
    void anInputItCannotReadIsNamedAndOutlinedInRed() {
        GameBoyCartridgeState undefined = GameBoyCartridgeSamples.withNotes(GameBoyCartridgeSamples.resting(), true,
                false, true, false);

        assertThat(texts(undefined, FILE, Orientation.UPRIGHT)).anyMatch(text -> text.contains("CLK sin definir")
                && text.contains("A, RD o WR sin definir"));
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage bad = draw(undefined, scheme);
            BufferedImage fine = draw(GameBoyCartridgeSamples.resting(), scheme);

            int middle = bad.getHeight() / 2;
            assertThat(new Color(bad.getRGB(1, middle))).isEqualTo(scheme.wireConflict());
            assertThat(new Color(fine.getRGB(1, middle))).isNotEqualTo(scheme.wireConflict());
        }
    }

    @Test
    void theSwitchableBankAndTheLastWriteHaveTheirColoursAtPaintTime() {
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage busy = draw(GameBoyCartridgeSamples.busy(), scheme);
            assertThat(contains(busy, GameBoyCartridgeInspectorFace.color(GameBoyCartridgeInspectorFace.Meaning.WRITE,
                    scheme))).as("write").isTrue();
            assertThat(contains(busy, GameBoyCartridgeInspectorFace.color(GameBoyCartridgeInspectorFace.Meaning.BANK,
                    scheme))).as("bank").isTrue();
        }
        assertThat(draw(GameBoyCartridgeSamples.busy(), ColorScheme.LIGHT).getRGB(40, 100))
                .isNotEqualTo(draw(GameBoyCartridgeSamples.busy(), ColorSchemes.DARK).getRGB(40, 100));
    }

    @Test
    void theGripRidgesAndTheArrowAreDrawn() {
        BufferedImage image = draw(GameBoyCartridgeSamples.busy(), ColorScheme.LIGHT);
        double width = image.getWidth();
        double height = image.getHeight();
        double[] arrow = GameBoyCartridgeShape.arrow(width, height);

        assertThat(image.getRGB(image.getWidth() / 2, (int) GameBoyCartridgeShape.ridgeY(1)))
                .isNotEqualTo(image.getRGB(image.getWidth() / 2, (int) (GameBoyCartridgeShape.ridgeY(1) + 2)));
        assertThat(arrow[5]).isGreaterThan(arrow[1]);
        assertThat(arrow[5]).isLessThan(height);
    }

    @Test
    void itIsInEnglishInEnglish() {
        Messages.initialize(Locale.ENGLISH);

        assertThat(texts(GameBoyCartridgeSamples.busy(), FILE, Orientation.UPRIGHT)).contains("bank 03",
                "RAM on · bank 0", "mode", "WR 0000 ← 0A", "juego.gb");
        assertThat(texts(VisibleState.NONE, Map.of(), Orientation.UPRIGHT)).contains("Game Boy Cartridge", "no file");
    }
}
