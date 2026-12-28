package cl.almejo.vsim.ui.paint;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The shared pieces of the faces of the CPU parts: the labelled value cell. */
class PartPanelsTest {

    private static final ColorScheme SCHEME = ColorScheme.LIGHT;

    private static List<GlyphRecordingGraphics.GlyphRun> cell(boolean lit) {
        GlyphRecordingGraphics graphics = GlyphRecordingGraphics.onImage(100, 40);
        try {
            PartPanels.valueCell(graphics, new Rectangle2D.Double(2, 2, 80, 20), "PC", PartPanels.SMALL_SIZE, "0100",
                    lit, new PartPanels.CellInsets(5, 7), SCHEME);
        } finally {
            graphics.dispose();
        }
        return graphics.glyphRuns();
    }

    private static Color colorOf(List<GlyphRecordingGraphics.GlyphRun> runs, String text) {
        return runs.stream().filter(run -> run.text().equals(text)).findFirst().orElseThrow().color();
    }

    @Test
    void aLitCellPaintsItsLabelAndValueInTheTextThatReadsOnTheLitColour() {
        List<GlyphRecordingGraphics.GlyphRun> runs = cell(true);

        assertThat(colorOf(runs, "PC")).isEqualTo(PartPanels.textOn(true, SCHEME));
        assertThat(colorOf(runs, "0100")).isEqualTo(PartPanels.textOn(true, SCHEME));
    }

    @Test
    void anUnlitCellDimsItsLabelButNotItsValue() {
        List<GlyphRecordingGraphics.GlyphRun> runs = cell(false);

        assertThat(colorOf(runs, "PC")).isEqualTo(PartPanels.dim(SCHEME));
        assertThat(colorOf(runs, "0100")).isEqualTo(SCHEME.text());
    }
}
