package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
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
 * The part turned and mirrored in every way (spec §12): the same panels, always upright, stacked in the tall body when
 * it is turned a quarter, with no text over another and none outside the body, full and compact, running, stopped
 * and with every warning, in both languages.
 */
class GameBoyCoreLayoutTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType FULL = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_CORE);
    private static final ComponentType COMPACT = FULL.specializedFor(Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false));
    private static final Map<String, Object> COMPACT_PARAMETERS = Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false);

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    /** A running state that lights things, with a bus line and the one that follows. */
    private static GameBoyCoreState running() {
        return GameBoyCoreSamples.after(12, GameBoyCoreSamples.MOCKUP_PROGRAM);
    }

    private static GameBoyCoreState withEveryWarning(GameBoyCoreState state) {
        return new GameBoyCoreState(state.state(), state.changed(), state.next(), true, true, true);
    }

    /** DMA holds the bus, with «Leer FF» an access was lost: the mark and the warning together. */
    private static GameBoyCoreState withDma(GameBoyCoreState state) {
        GameBoyCoreState lost = GameBoyCoreSamples.withDmaWarnings(state, 0xC000);
        return new GameBoyCoreState(lost.state(), state.changed(), state.next(), false, false, false, true, false);
    }

    private static List<GlyphRecordingGraphics.GlyphRun> painted(ComponentType type, Map<String, Object> parameters,
                                                                 VisibleState state, Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, type, parameters, state, orientation).glyphRuns();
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

    private static void assertCleanInEveryOrientation(ComponentType type, Map<String, Object> parameters,
                                                      VisibleState state, String what) {
        for (Orientation orientation : Orientation.all()) {
            List<GlyphRecordingGraphics.GlyphRun> runs = painted(type, parameters, state, orientation);
            String where = "%s in %s".formatted(what, orientation);
            assertThat(overlaps(runs)).as("texts over texts, %s", where).isEmpty();
            Rectangle2D body = MirroredPainting.placedBox(type, parameters, orientation);
            for (GlyphRecordingGraphics.GlyphRun run : runs) {
                assertThat(run.upright()).as("«%s» upright, %s", run.text(), where).isTrue();
                assertThat(body.contains(run.screenBounds())).as("«%s» %s inside the body %s, %s", run.text(),
                        run.screenBounds(), body, where).isTrue();
            }
        }
    }

    @Test
    void theFullPartHasNoTextOverAnotherOrOutsideItsBodyInAnyOrientation() {
        assertCleanInEveryOrientation(FULL, Map.of(), running(), "full, running");
        assertCleanInEveryOrientation(FULL, Map.of(), GameBoyCoreSamples.stopped(), "full, stopped");
        assertCleanInEveryOrientation(FULL, Map.of(), withEveryWarning(running()), "full, with warnings");
        assertCleanInEveryOrientation(FULL, Map.of(GameBoyCoreTypes.SHOW_BUS, false), running(), "full, no bus");
    }

    @Test
    void theReleasedBusMarkAndTheLostAccessWarningFitInEveryOrientationAndLanguage() {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            assertCleanInEveryOrientation(FULL, Map.of(), withDma(running()), "full, DMA " + locale);
            assertCleanInEveryOrientation(COMPACT, COMPACT_PARAMETERS, withDma(running()), "compact, DMA " + locale);
            assertCleanInEveryOrientation(FULL, Map.of(), GameBoyCoreSamples.released(running()),
                    "full, released " + locale);
        }
    }

    @Test
    void theCompactPartHasNoTextOverAnotherOrOutsideItsBodyInAnyOrientation() {
        assertCleanInEveryOrientation(COMPACT, COMPACT_PARAMETERS, running(), "compact, running");
        assertCleanInEveryOrientation(COMPACT, COMPACT_PARAMETERS, GameBoyCoreSamples.stopped(), "compact, stopped");
        assertCleanInEveryOrientation(COMPACT, COMPACT_PARAMETERS, withEveryWarning(running()),
                "compact, with warnings");
    }

    @Test
    void theEnglishTextsFitTooInEveryOrientation() {
        Messages.initialize(Locale.ENGLISH);

        assertCleanInEveryOrientation(FULL, Map.of(), withEveryWarning(running()), "full, English");
        assertCleanInEveryOrientation(COMPACT, COMPACT_PARAMETERS, withEveryWarning(running()), "compact, English");
    }

    @Test
    void turnedAQuarterThePanelsAreStackedInOneColumnInTheirOrder() {
        for (Orientation orientation : Orientation.all()) {
            if (orientation.rotation().quarterTurns() % 2 == 0) {
                continue;
            }
            List<GlyphRecordingGraphics.GlyphRun> runs = painted(FULL, Map.of(), running(), orientation);
            List<Double> tops = new ArrayList<>();
            for (String title : List.of("INSTRUCCIÓN", "REGISTROS", "BANDERAS", "PUNTEROS")) {
                tops.add(runs.stream().filter(run -> run.text().equals(title)).findFirst().orElseThrow()
                        .screenBounds().getY());
            }

            assertThat(tops).as("the panels run down the screen in %s", orientation).isSorted();
            Rectangle2D body = MirroredPainting.placedBox(FULL, Map.of(), orientation);
            assertThat(body.getHeight()).as("tall body in %s", orientation).isGreaterThan(body.getWidth());
        }
    }

    @Test
    void theInstructionOfATurnedPartIsReadInFull() {
        for (Orientation orientation : Orientation.all()) {
            List<String> texts = painted(FULL, Map.of(), running(), orientation).stream()
                    .map(GlyphRecordingGraphics.GlyphRun::text).toList();

            assertThat(texts).as("in %s", orientation).contains("INSTRUCCIÓN", "REGISTROS", "BANDERAS", "PUNTEROS",
                    "BUS", "CALL 0010");
        }
    }

    @Test
    void everyPinKeepsItsNameAndNoNameCoversAnother() {
        for (Orientation orientation : Orientation.all()) {
            List<String> texts = painted(FULL, Map.of(), running(), orientation).stream()
                    .map(GlyphRecordingGraphics.GlyphRun::text).toList();

            assertThat(texts).as("in %s", orientation).contains("CLK", "RST", "DI[8]", "IRQ[5]", "A[16]", "DO[8]",
                    "RD", "WR", "HALT", "IACK[5]");
        }
    }
}
