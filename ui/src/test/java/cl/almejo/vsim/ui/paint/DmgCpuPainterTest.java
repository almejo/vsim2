package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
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

import static org.assertj.core.api.Assertions.assertThat;

/** The «DMG-CPU»'s face «Con pestañas» (spec 2026-12-23-dmg-cpu §6). */
class DmgCpuPainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType CHIP = StandardComponentTypes.registry()
            .require(StandardComponentTypes.DMG_CPU);
    private static final List<String> BLOCKS = List.of(DmgCpuTypes.BLOCK_CORE, DmgCpuTypes.BLOCK_VIDEO,
            DmgCpuTypes.BLOCK_SOUND, DmgCpuTypes.BLOCK_SYSTEM);

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
        SteadySoundShown.clear();
    }

    private static Map<String, Object> open(String block) {
        return Map.of(DmgCpuTypes.OPEN_BLOCK, block);
    }

    private static List<String> texts(String block, VisibleState state) {
        return MirroredPainting.painted(PAINTERS, CHIP, open(block), state, Orientation.UPRIGHT).glyphRuns()
                .stream().map(GlyphRecordingGraphics.GlyphRun::text).toList();
    }

    @Test
    void theChipHasItsOwnPainterWithItsOwnIcon() {
        ComponentPainter painter = PAINTERS.painterFor(StandardComponentTypes.DMG_CPU);

        assertThat(painter).isInstanceOf(DmgCpuPainter.class).isInstanceOf(CpuButtonsPainter.class)
                .isInstanceOf(SoundControlsPainter.class).isInstanceOf(FaceChoicePainter.class);
        assertThat(painter.iconDrawing()).isPresent();
    }

    @Test
    void everyBlockShowsTheTitleTheFourRowsAndEveryPinName() {
        for (String block : BLOCKS) {
            assertThat(texts(block, DmgCpuSamples.running())).as(block).contains("DMG-CPU", "Núcleo", "Video",
                    "Sonido", "Sistema", "CLK", "RST", "BOT[8]", "A[16]", "DO[8]", "RD", "WR", "DI[8]", "CS",
                    "D[16]", "WE", "INI", "pantalla");
        }
    }

    @Test
    void theCoreBlockShowsWhatTheLooseCoreShowsAndIme() {
        assertThat(texts(DmgCpuTypes.BLOCK_CORE, DmgCpuSamples.running())).contains("INSTRUCCIÓN", "REGISTROS",
                "BANDERAS", "PUNTEROS", "BUS", "AF", "HL", "SP", "PC", "IME 0");
    }

    @Test
    void theVideoBlockShowsTheLineTheLampsAndTheTwelveRegisters() {
        assertThat(texts(DmgCpuTypes.BLOCK_VIDEO, DmgCpuSamples.running())).contains("LY 087",
                "pantalla encendida", "DMA libre", "cuadro", "línea", "REGISTROS", "LCDC", "STAT", "SCY", "SCX",
                "LY", "LYC", "DMA", "BGP", "OBP0", "OBP1", "WY", "WX");
    }

    @Test
    void theSoundBlockShowsTheChannelsTheWholePartAndTheContinuousSwitch() {
        SteadySoundShown.show(java.util.OptionalDouble.of(0.76), false);

        List<String> shown = texts(DmgCpuTypes.BLOCK_SOUND, DmgCpuSamples.running());

        assertThat(shown).contains("1 · pulso con barrido", "2 · pulso", "3 · onda", "4 · ruido", "Toda la pieza",
                "continuo · suena a ×0,76");
        assertThat(shown).anyMatch(text -> text.startsWith("encendido · paso"));
    }

    @Test
    void theSystemBlockShowsTheTimerBothFlagColumnsTheButtonsAndTheLastAccess() {
        DmgCpuState running = DmgCpuSamples.running();

        assertThat(texts(DmgCpuTypes.BLOCK_SYSTEM, running)).contains("TEMPORIZADOR", "BANDERAS IF", "IE",
                "DIV", "TIMA", "TMA", "0 cuadro", "4 botones", "CONTROL (FF00)", "derecha", "Start",
                "BIOS: apagada", "botones: A").anyMatch(text -> text.startsWith("RD "));
    }

    @Test
    void theRowsSayWhatEachBlockIsDoingWhicheverIsOpen() {
        List<String> shown = texts(DmgCpuTypes.BLOCK_VIDEO, DmgCpuSamples.stopped());

        assertThat(shown).contains("Detenido en 0000", "LY 087 · modo 0 · espera", "suenan 1 2 3 4",
                "IF 00011 · TIMA 1A · A");
    }

    @Test
    void theUndefinedInputsShowInTheThreeRowsOfTheThreeBlocksThatSayThem() {
        List<String> shown = texts(DmgCpuTypes.BLOCK_VIDEO, DmgCpuSamples.everyNote());

        assertThat(shown).contains("CLK sin definir · RST sin definir", "CLK indefinido · RST indefinido");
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
        for (Orientation orientation : Orientation.rotations()) {
            List<GlyphRecordingGraphics.GlyphRun> runs = MirroredPainting.painted(PAINTERS, CHIP, parameters, state,
                    orientation).glyphRuns();
            String where = "%s in %s".formatted(what, orientation);
            assertThat(overlaps(runs)).as("texts over texts, %s", where).isEmpty();
            Rectangle2D body = MirroredPainting.placedBox(CHIP, parameters, orientation);
            for (GlyphRecordingGraphics.GlyphRun run : runs) {
                assertThat(run.upright()).as("«%s» upright, %s", run.text(), where).isTrue();
                assertThat(body.contains(run.screenBounds())).as("«%s» inside the body, %s", run.text(), where)
                        .isTrue();
            }
        }
    }

    @Test
    void nothingOverlapsOrLeavesTheBodyInBothLanguagesWithEveryNoteAndTheLongestTexts() {
        Map<String, Object> muted = Map.of(GameBoySoundTypes.MUTED, true);
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            SteadySoundShown.show(java.util.OptionalDouble.of(1.0), false);
            SteadySoundShown.show(java.util.OptionalDouble.of(0.76), false);
            for (String block : BLOCKS) {
                assertClean(open(block), DmgCpuSamples.running(), block + " running " + locale);
                assertClean(open(block), DmgCpuSamples.everyNote(), block + " every note " + locale);
                assertClean(open(block), DmgCpuSamples.stopped(), block + " stopped " + locale);
                assertClean(open(block), VisibleState.NONE, block + " at rest " + locale);
                Map<String, Object> mutedAndOpen = new java.util.HashMap<>(muted);
                mutedAndOpen.put(DmgCpuTypes.OPEN_BLOCK, block);
                assertClean(mutedAndOpen, DmgCpuSamples.running(), block + " muted " + locale);
            }
        }
    }

    @Test
    void theOtherTwoFacesPlaceAndPaintForNow() {
        for (String form : List.of(DmgCpuTypes.FORM_FULL, DmgCpuTypes.FORM_COMPACT)) {
            Map<String, Object> parameters = Map.of(DmgCpuTypes.FORM, form);
            ComponentType shaped = CHIP.specializedFor(parameters);
            assertThat(MirroredPainting.painted(PAINTERS, shaped, parameters, DmgCpuSamples.running(),
                    Orientation.UPRIGHT).glyphRuns()).as(form).isNotEmpty();
        }
    }
}
