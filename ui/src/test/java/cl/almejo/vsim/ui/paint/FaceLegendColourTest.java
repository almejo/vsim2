package cl.almejo.vsim.ui.paint;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A face and its legend say the same with a colour: what the legend shows for a meaning (its {@code panelColor}) is
 * what the face draws that meaning with, the text of it darkened as far as it needs to be read.
 */
class FaceLegendColourTest {

    private static final List<ColorScheme> SCHEMES = List.of(ColorScheme.LIGHT, ColorSchemes.DARK);
    private static final int SIDE = 800;

    @Test
    void theStoppedRedOfEachCpuIsTheOneItsLegendShows() {
        for (ColorScheme scheme : SCHEMES) {
            assertThat(textColours(painter -> Cpu6502InspectorFace.paint(painter, Cpu6502Samples.stopped(), scheme)))
                    .contains(readable(Cpu6502InspectorFace.Meaning.STOPPED.panelColor(), scheme));
            assertThat(textColours(painter -> GameBoyCoreInspectorFace.paint(painter, GameBoyCoreSamples.stopped(),
                    scheme))).contains(readable(GameBoyCoreInspectorFace.Meaning.STOPPED.panelColor(), scheme));
            assertThat(textColours(painter -> RiscvCoreInspectorFace.paint(painter, RiscvCoreSamples.after(12, 0),
                    scheme))).contains(readable(RiscvCoreInspectorFace.Meaning.STOPPED.panelColor(), scheme));
        }
    }

    @Test
    void theCompressedMarkOfTheRiscvHasTheReadColourOfItsLegend() {
        for (ColorScheme scheme : SCHEMES) {
            assertThat(textColours(painter -> RiscvCoreInspectorFace.paint(painter,
                    RiscvCoreSamples.after(2, 0x00010001, 0x00010001), scheme)))
                    .contains(readable(RiscvCoreInspectorFace.Meaning.READ.panelColor(), scheme));
        }
    }

    @Test
    void theSystemsFlagsAccessAndNotesHaveTheColoursOfItsLegend() {
        for (ColorScheme scheme : SCHEMES) {
            Consumer<Graphics2D> busy = painter -> GameBoySystemInspectorFace.paint(painter,
                    GameBoySystemSamples.busy(), scheme);
            assertThat(textColours(busy)).contains(
                    readable(GameBoySystemInspectorFace.Meaning.ACKNOWLEDGED.panelColor(), scheme),
                    readable(GameBoySystemInspectorFace.Meaning.READ.panelColor(), scheme));
            assertThat(pixels(busy)).contains(
                    GameBoySystemInspectorFace.Meaning.FLAG.panelColor().color(scheme).getRGB());
            assertThat(textColours(painter -> GameBoySystemInspectorFace.paint(painter,
                    GameBoySystemSamples.withNotes(GameBoySystemSamples.busy(), true, true, true), scheme)))
                    .contains(GameBoySystemInspectorFace.Meaning.PROBLEM.panelColor().color(scheme));
        }
    }

    @Test
    void theCartridgesNotesHaveTheProblemColourOfItsLegend() {
        for (ColorScheme scheme : SCHEMES) {
            assertThat(textColours(painter -> GameBoyCartridgeInspectorFace.paint(painter,
                    GameBoyCartridgeSamples.withNotes(GameBoyCartridgeSamples.busy(), true, true, true, true), "",
                    scheme))).contains(GameBoyCartridgeInspectorFace.Meaning.PROBLEM.panelColor().color(scheme));
        }
    }

    private static Color readable(PanelColor role, ColorScheme scheme) {
        return PartPanels.readable(role.color(scheme), scheme);
    }

    private static List<Color> textColours(Consumer<Graphics2D> face) {
        GlyphRecordingGraphics graphics = GlyphRecordingGraphics.onImage(SIDE, SIDE);
        face.accept(graphics);
        return graphics.glyphRuns().stream().map(GlyphRecordingGraphics.GlyphRun::color).toList();
    }

    private static int[] pixels(Consumer<Graphics2D> face) {
        BufferedImage image = new BufferedImage(SIDE, SIDE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        face.accept(graphics);
        graphics.dispose();
        return image.getRGB(0, 0, SIDE, SIDE, null, 0, SIDE);
    }
}
