package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.RiscvCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.riscv.Rv32Inputs;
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

/** The part turned and mirrored in every way, full and compact: no text over another and none outside the body. */
class RiscvCoreLayoutTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType FULL = StandardComponentTypes.registry()
            .require(StandardComponentTypes.RISCV_CORE);
    private static final ComponentType COMPACT = FULL.specializedFor(Map.of(RiscvCoreTypes.SHOW_REGISTERS, false));
    private static final Map<String, Object> COMPACT_PARAMETERS = Map.of(RiscvCoreTypes.SHOW_REGISTERS, false);
    /** csrrw zero,mstatus,zero and amoswap.w.aqrl a0,a1,(a2): long names. */
    private static final int[] LONG_NAMES = {0x30001073, 0x0EB6252F};

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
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

    private static void assertClean(ComponentType type, Map<String, Object> parameters, VisibleState state,
                                    String what) {
        for (Orientation orientation : Orientation.all()) {
            List<GlyphRecordingGraphics.GlyphRun> runs = MirroredPainting
                    .painted(PAINTERS, type, parameters, state, orientation).glyphRuns();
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

    private static Map<String, VisibleState> states() {
        return Map.of(
                "storing", RiscvCoreSamples.after(4, RiscvCoreSamples.MOCKUP_PROGRAM),
                "loaded", RiscvCoreSamples.after(9, RiscvCoreSamples.MOCKUP_PROGRAM),
                "waiting", RiscvCoreSamples.after(2, RiscvCoreSamples.WAIT_PROGRAM),
                "trapped", RiscvCoreSamples.after(1, RiscvCoreSamples.ECALL_PROGRAM),
                "unanswered", RiscvCoreSamples.unanswered(),
                "warnings", RiscvCoreSamples.withEveryWarning(RiscvCoreSamples.after(4,
                        RiscvCoreSamples.MOCKUP_PROGRAM)),
                "long names", RiscvCoreSamples.after(2, LONG_NAMES),
                "interrupted", RiscvCoreSamples.after(3, new Rv32Inputs(false, true, false),
                        RiscvCoreSamples.MOCKUP_PROGRAM));
    }

    @Test
    void theFullPartHasNoTextOverAnotherOrOutsideItsBodyInAnyOrientationAndLanguage() {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            states().forEach((name, state) -> assertClean(FULL, Map.of(), state, "full " + name + " " + locale));
        }
    }

    @Test
    void theCompactPartHasNoTextOverAnotherOrOutsideItsBodyInAnyOrientationAndLanguage() {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            states().forEach((name, state) -> assertClean(COMPACT, COMPACT_PARAMETERS, state,
                    "compact " + name + " " + locale));
        }
    }
}
