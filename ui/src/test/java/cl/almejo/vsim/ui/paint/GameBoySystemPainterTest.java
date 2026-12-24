package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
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

/** The drawing of the «Sistema Game Boy» (mockup 2026-12-21): its panels, its pins' names and its colours. */
class GameBoySystemPainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType TYPE = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_SYSTEM);

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<String> texts(VisibleState state, Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, TYPE, Map.of(), state, orientation).glyphRuns().stream()
                .map(GlyphRecordingGraphics.GlyphRun::text).toList();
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
    void theFaceHasItsTitleThePanelsTheRegistersAndTheFlagNames() {
        List<String> shown = texts(GameBoySystemSamples.busy(), Orientation.UPRIGHT);

        assertThat(shown).contains("Sistema Game Boy", "TEMPORIZADOR", "BANDERAS IF", "DIV", "TIMA", "TMA", "01", "1A",
                "C0", "262144 Hz", "0 cuadro", "1 línea", "2 tiempo", "3 serie", "4 botones", "← IACK",
                "RD FF04 → 01", "botones: A");
    }

    @Test
    void theAcknowledgeMarkIsOnlyOnTheFlagTheCoreTook() {
        List<String> shown = texts(GameBoySystemSamples.busy(), Orientation.UPRIGHT);

        assertThat(shown.stream().filter("← IACK"::equals)).hasSize(1);
        assertThat(texts(GameBoySystemSamples.resting(0), Orientation.UPRIGHT)).doesNotContain("← IACK");
    }

    @Test
    void aRestingSystemHasNoAccessYetAndNoButtons() {
        assertThat(texts(GameBoySystemSamples.resting(0), Orientation.UPRIGHT)).contains("sin accesos todavía",
                "botones: ninguno", "apagado");
    }

    @Test
    void thePinsAreNamedWithTheirWidthsInEveryTurn() {
        for (Orientation orientation : Orientation.all().stream().filter(candidate -> !candidate.mirrored())
                .toList()) {
            assertThat(texts(VisibleState.NONE, orientation)).as(orientation.toString()).contains("CLK", "RST",
                    "A[16]", "DO[8]", "RD", "WR", "DI[8]", "IRQ[5]", "IACK[5]", "INT[2]", "BOT[8]", "DIV", "BIOS",
                    "BOOT");
        }
    }

    @Test
    void anInputItCannotReadIsNamedAndOutlinedInRed() {
        GameBoySystemState undefined = GameBoySystemSamples.withNotes(GameBoySystemSamples.resting(0), true, false,
                true);

        assertThat(texts(undefined, Orientation.UPRIGHT)).anyMatch(text -> text.contains("CLK sin definir")
                && text.contains("A, RD o WR sin definir"));
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage bad = draw(undefined, scheme);
            BufferedImage fine = draw(GameBoySystemSamples.resting(0), scheme);

            int middle = bad.getHeight() / 2;
            assertThat(new Color(bad.getRGB(1, middle))).isEqualTo(scheme.wireConflict());
            assertThat(new Color(fine.getRGB(1, middle))).isNotEqualTo(scheme.wireConflict());
        }
    }

    @Test
    void aRaisedFlagIsALampInTheSchemesOneColourAtPaintTime() {
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            assertThat(contains(draw(GameBoySystemSamples.busy(), scheme), scheme.wireOne())).as("raised").isTrue();
            assertThat(contains(draw(GameBoySystemSamples.resting(0), scheme), scheme.wireOne())).as("none").isFalse();
        }
    }

    @Test
    void theColoursFollowTheSchemeAtPaintTimeNotAtConstruction() {
        BufferedImage light = draw(GameBoySystemSamples.busy(), ColorScheme.LIGHT);
        BufferedImage dark = draw(GameBoySystemSamples.busy(), ColorSchemes.DARK);

        assertThat(light.getRGB(30, 30)).isNotEqualTo(dark.getRGB(30, 30));
    }

    @Test
    void itIsInEnglishInEnglish() {
        Messages.initialize(Locale.ENGLISH);

        assertThat(texts(GameBoySystemSamples.busy(), Orientation.UPRIGHT)).contains("Game Boy System", "TIMER",
                "IF FLAGS", "0 frame", "2 timer", "buttons: A", "262144 Hz");
    }

    @Test
    void thePaletteAndAPartNobodySimulatesShowTheSystemAfterAReset() {
        assertThat(texts(VisibleState.NONE, Orientation.UPRIGHT)).contains("TEMPORIZADOR", "sin accesos todavía");
    }

    @Test
    void theSummaryNamesTheFlagsTheRegistersTheRateAndTheLastAccess() {
        assertThat(GameBoySystemInspectorFace.summary(GameBoySystemSamples.busy())).isEqualTo(
                "IF cuadro, línea, DIV 01, TIMA 1A, TMA C0, temporizador 262144 Hz, RD FF04 → 01");
        assertThat(GameBoySystemInspectorFace.summary(VisibleState.NONE)).startsWith("IF ninguna, DIV 00");
    }

    @Test
    void everyFlagButtonAndMeaningHasItsTextInBothLanguages() {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            for (int bit = 0; bit < 5; bit++) {
                assertThat(GameBoySystemTexts.flagName(bit)).as("%s flag %d", locale, bit)
                        .doesNotContain("gameBoySystem");
                assertThat(GameBoySystemTexts.flagMeaning(bit)).as("%s meaning %d", locale, bit)
                        .doesNotContain("gameBoySystem");
            }
            assertThat(GameBoySystemTexts.buttons(0xFF)).as(locale.toString()).doesNotContain("gameBoySystem")
                    .contains(",");
        }
    }
}
