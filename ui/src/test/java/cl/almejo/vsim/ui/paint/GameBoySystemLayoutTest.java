package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «Sistema Game Boy» turned and mirrored in every way: the same face, always upright, with no text over another
 * and none outside the body, running and with every warning, in both languages; every pin keeps its name.
 */
class GameBoySystemLayoutTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType TYPE = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_SYSTEM);

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static GameBoySystemState withEveryWarning() {
        return GameBoySystemSamples.withNotes(GameBoySystemSamples.busy(), true, true, true);
    }

    private static List<String> overlaps(List<GlyphRecordingGraphics.GlyphRun> runs) {
        List<String> found = new ArrayList<>();
        for (int first = 0; first < runs.size(); first++) {
            for (int second = first + 1; second < runs.size(); second++) {
                Rectangle2D firstBox = runs.get(first).screenBounds();
                Rectangle2D secondBox = runs.get(second).screenBounds();
                if (firstBox.intersects(secondBox)) {
                    found.add("«%s» %s over «%s» %s".formatted(runs.get(first).text(), firstBox,
                            runs.get(second).text(), secondBox));
                }
            }
        }
        return found;
    }

    private static void assertCleanInEveryOrientation(VisibleState state, String what) {
        for (Orientation orientation : Orientation.all()) {
            List<GlyphRecordingGraphics.GlyphRun> runs = MirroredPainting.painted(PAINTERS, TYPE, Map.of(), state,
                    orientation).glyphRuns();
            String where = "%s in %s".formatted(what, orientation);
            assertThat(overlaps(runs)).as("texts over texts, %s", where).isEmpty();
            Rectangle2D body = MirroredPainting.placedBox(TYPE, Map.of(), orientation);
            for (GlyphRecordingGraphics.GlyphRun run : runs) {
                assertThat(run.upright()).as("«%s» upright, %s", run.text(), where).isTrue();
                assertThat(body.contains(run.screenBounds())).as("«%s» %s inside the body %s, %s", run.text(),
                        run.screenBounds(), body, where).isTrue();
            }
        }
    }

    @Test
    void noTextIsOverAnotherOrOutsideTheBodyInAnyOrientation() {
        assertCleanInEveryOrientation(GameBoySystemSamples.busy(), "running");
        assertCleanInEveryOrientation(GameBoySystemSamples.resting(0), "resting");
        assertCleanInEveryOrientation(withEveryWarning(), "with warnings");
    }

    @Test
    void theEnglishTextsFitTooInEveryOrientation() {
        Messages.initialize(Locale.ENGLISH);

        assertCleanInEveryOrientation(withEveryWarning(), "English, with warnings");
    }

    @Test
    void everyPinKeepsItsNameInEveryOrientation() {
        for (Orientation orientation : Orientation.all()) {
            List<String> texts = MirroredPainting.painted(PAINTERS, TYPE, Map.of(), GameBoySystemSamples.busy(),
                    orientation).glyphRuns().stream().map(GlyphRecordingGraphics.GlyphRun::text).toList();

            assertThat(texts).as("in %s", orientation).contains("CLK", "RST", "A[16]", "DO[8]", "RD", "WR", "DI[8]",
                    "IRQ[5]", "IACK[5]", "INT[2]", "BOT[8]", "DIV", "BIOS", "BOOT", "TEMPORIZADOR", "BANDERAS IF");
        }
    }

    @Test
    void theTimersSecondRowIsWhollyInsideItsPanel() {
        // A row is placed by its centre: half the text hangs below it (it once crossed the panel's bottom line).
        double secondRowBottom = GameBoySystemFace.TIMER_TOP + GameBoySystemFace.FIRST_TIMER_ROW
                + GameBoySystemFace.TIMER_ROW_STEP + GameBoyCorePanels.SMALL_SIZE / 2;

        assertThat(secondRowBottom).isLessThan(GameBoySystemFace.TIMER_TOP + GameBoySystemFace.TIMER_HEIGHT);
    }
}
