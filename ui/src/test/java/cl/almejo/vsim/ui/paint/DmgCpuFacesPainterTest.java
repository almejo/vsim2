package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.GameBoySoundTypes;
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
import java.util.OptionalDouble;

import static org.assertj.core.api.Assertions.assertThat;

/** The «DMG-CPU»'s faces «Completa» and «Compacta» (spec 2026-12-23-dmg-cpu §6). */
class DmgCpuFacesPainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType CHIP = StandardComponentTypes.registry()
            .require(StandardComponentTypes.DMG_CPU);
    private static final Map<String, Object> FULL = Map.of(DmgCpuTypes.FORM, DmgCpuTypes.FORM_FULL);
    private static final Map<String, Object> COMPACT = Map.of(DmgCpuTypes.FORM, DmgCpuTypes.FORM_COMPACT);
    private static final List<String> PIN_NAMES = List.of("DMG-CPU", "CLK", "RST", "BOT[8]", "A[16]", "DO[8]", "RD",
            "WR", "DI[8]", "CS", "D[16]", "WE", "INI", "pantalla");
    private static final String ALL_HELD = "IF 00011 · TIMA 1A · 8 botones";

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
        SteadySoundShown.clear();
    }

    private static List<GlyphRecordingGraphics.GlyphRun> runs(Map<String, Object> parameters, VisibleState state,
                                                             Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, CHIP.specializedFor(parameters), parameters, state, orientation)
                .glyphRuns();
    }

    private static List<String> texts(Map<String, Object> parameters, VisibleState state) {
        return runs(parameters, state, Orientation.UPRIGHT).stream().map(GlyphRecordingGraphics.GlyphRun::text)
                .toList();
    }

    /** A running chip with all eight buttons held and nothing else to note. */
    private static DmgCpuState everyButtonHeld() {
        DmgCpuState running = DmgCpuSamples.running();
        GameBoySystemState system = running.system();
        return DmgCpuSamples.state(running.core(), running.video(),
                new GameBoySystemState(system.registers(), 0xFF, false, false, false), running.sound());
    }

    @Test
    void theFullFaceShowsTheFourBlocksAtOnceWithTheirNames() {
        SteadySoundShown.show(OptionalDouble.of(0.76), false);

        List<String> shown = texts(FULL, DmgCpuSamples.running());

        assertThat(shown).containsAll(PIN_NAMES).contains("Núcleo", "Video", "Sonido", "Sistema", "INSTRUCCIÓN",
                "REGISTROS", "BANDERAS", "PUNTEROS", "IME 0", "LY 087", "DMA libre", "cuadro", "línea",
                "1 · pulso con barrido", "4 · ruido", "Toda la pieza", "continuo · suena a ×0,76", "TEMPORIZADOR",
                "BANDERAS IF", "IE", "0 cuadro", "botones: A");
    }

    @Test
    void theFullFaceLeavesTheVideoRegistersAndTheButtonsPanelToPropiedades() {
        assertThat(texts(FULL, DmgCpuSamples.running())).contains("INSTRUCCIÓN")
                .doesNotContain("LCDC", "CONTROL (FF00)", "BIOS: apagada");
    }

    @Test
    void theCompactFaceShowsTheFourSummariesAndNoBlockNorSwitch() {
        List<String> shown = texts(COMPACT, DmgCpuSamples.stopped());

        assertThat(shown).containsAll(PIN_NAMES).contains("Núcleo", "Video", "Sonido", "Sistema",
                "Detenido en 0000", "LY 087 · modo 0 · espera", "suenan 1 2 3 4", "IF 00011 · TIMA 1A · A")
                .doesNotContain("INSTRUCCIÓN", "TEMPORIZADOR", "Toda la pieza")
                .noneMatch(text -> text.startsWith("sonido continuo") || text.startsWith("continuo"));
    }

    @Test
    void aSummaryWithAllTheButtonsHeldCountsThem() {
        assertThat(texts(COMPACT, everyButtonHeld())).contains(ALL_HELD);
        assertThat(texts(Map.of(), everyButtonHeld())).contains(ALL_HELD);
    }

    private static List<String> overlaps(List<GlyphRecordingGraphics.GlyphRun> runs) {
        List<String> found = new ArrayList<>();
        for (int first = 0; first < runs.size(); first++) {
            for (int second = first + 1; second < runs.size(); second++) {
                if (runs.get(first).screenBounds().intersects(runs.get(second).screenBounds())) {
                    found.add("«%s» over «%s»".formatted(runs.get(first).text(), runs.get(second).text()));
                }
            }
        }
        return found;
    }

    private static void assertClean(Map<String, Object> parameters, VisibleState state, String what) {
        ComponentType shaped = CHIP.specializedFor(parameters);
        for (Orientation orientation : Orientation.rotations()) {
            List<GlyphRecordingGraphics.GlyphRun> runs = runs(parameters, state, orientation);
            String where = "%s in %s".formatted(what, orientation);
            assertThat(overlaps(runs)).as("texts over texts, %s", where).isEmpty();
            Rectangle2D body = MirroredPainting.placedBox(shaped, parameters, orientation);
            for (GlyphRecordingGraphics.GlyphRun run : runs) {
                assertThat(run.upright()).as("«%s» upright, %s", run.text(), where).isTrue();
                assertThat(body.contains(run.screenBounds())).as("«%s» inside the body, %s", run.text(), where)
                        .isTrue();
            }
        }
    }

    @Test
    void nothingOverlapsOrLeavesTheBodyInEitherFaceInBothLanguagesAndEveryTurn() {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            SteadySoundShown.show(OptionalDouble.of(1.0), false);
            SteadySoundShown.show(OptionalDouble.of(0.76), false);
            for (Map<String, Object> form : List.of(FULL, COMPACT)) {
                String what = form.get(DmgCpuTypes.FORM) + " " + locale;
                assertClean(form, DmgCpuSamples.running(), "running " + what);
                assertClean(form, DmgCpuSamples.everyNote(), "every note " + what);
                assertClean(form, DmgCpuSamples.stopped(), "stopped " + what);
                assertClean(form, everyButtonHeld(), "all buttons " + what);
                assertClean(form, VisibleState.NONE, "at rest " + what);
                Map<String, Object> muted = new java.util.HashMap<>(form);
                muted.put(GameBoySoundTypes.MUTED, true);
                assertClean(muted, DmgCpuSamples.running(), "muted " + what);
            }
        }
    }

    /** The compact face's rows are 214 pixels wide and centred: no summary may be wider than its row. */
    @Test
    void noSummaryOfTheCompactFaceIsWiderThanItsRow() {
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            for (DmgCpuState state : List.of(DmgCpuSamples.everyNote(), everyButtonHeld())) {
                Rectangle2D body = MirroredPainting.placedBox(CHIP.specializedFor(COMPACT), COMPACT,
                        Orientation.UPRIGHT);
                double left = body.getCenterX() - 107;
                for (GlyphRecordingGraphics.GlyphRun run : runs(COMPACT, state, Orientation.UPRIGHT)) {
                    if (run.text().contains(" · ")) {
                        assertThat(run.screenBounds().getMinX()).as(run.text()).isGreaterThanOrEqualTo(left);
                        assertThat(run.screenBounds().getMaxX()).as(run.text()).isLessThanOrEqualTo(left + 214);
                    }
                }
            }
        }
    }

    /** The «Sonido continuo» row of the sound block has one line when off or with no drop: it goes in the middle. */
    @Test
    void theContinuousSwitchOfTheBlockHasItsTextInTheMiddleOfItsRow() {
        Map<String, Object> sound = Map.of(DmgCpuTypes.OPEN_BLOCK, DmgCpuTypes.BLOCK_SOUND);
        SteadySoundShown.show(OptionalDouble.of(0.76), false);
        Rectangle2D body = MirroredPainting.placedBox(CHIP, sound, Orientation.UPRIGHT);
        double middle = body.getCenterY() - 370 / 2.0 + 3 + 144 + 200 + 13;

        Rectangle2D text = runs(sound, DmgCpuSamples.running(), Orientation.UPRIGHT).stream()
                .filter(run -> run.text().startsWith("continuo")).findFirst().orElseThrow().screenBounds();

        assertThat(text.getCenterY()).isBetween(middle - 1.5, middle + 1.5);
    }
}
