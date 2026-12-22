package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.sm83.Sm83Problem;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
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
 * The approved drawing of the «Núcleo Game Boy (SM83)» (mockup 2026-12-19): the panels, the bus line, what is lit, the
 * compact form, the stopped state, and the colours that come from the scheme at paint time.
 */
class GameBoyCorePainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType FULL = StandardComponentTypes.registry()
            .require(StandardComponentTypes.GAME_BOY_CORE);
    private static final ComponentType COMPACT = FULL.specializedFor(Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false));

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<String> texts(ComponentType type, Map<String, Object> parameters, VisibleState state) {
        return MirroredPainting.painted(PAINTERS, type, parameters, state, Orientation.UPRIGHT).glyphRuns().stream()
                .map(GlyphRecordingGraphics.GlyphRun::text).toList();
    }

    private static BufferedImage draw(ComponentType type, Map<String, Object> parameters, VisibleState state,
                                      ColorScheme scheme) {
        int width = type.size().width() * 8;
        int height = type.size().height() * 8;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(scheme.background());
        graphics.fillRect(0, 0, width, height);
        PAINTERS.painterFor(type.id()).paint(graphics, type, parameters, state, scheme);
        graphics.dispose();
        return image;
    }

    @Test
    void theFullPartHasTheFourTitledPanelsAndTheBusLine() {
        GameBoyCoreState state = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);

        List<String> shown = texts(FULL, Map.of(), state);

        assertThat(shown).contains("Núcleo Game Boy (SM83)", "INSTRUCCIÓN", "REGISTROS", "BANDERAS", "PUNTEROS", "BUS",
                "0000", "LD SP,FFFE", "RD 0002 → FF", "SP", "PC");
    }

    @Test
    void theRegisterPairsShowBothHalvesAndTheSixteenBitValue() {
        GameBoyCoreState state = GameBoyCoreSamples.after(5, GameBoyCoreSamples.MOCKUP_PROGRAM);

        List<String> shown = texts(FULL, Map.of(), state);

        assertThat(shown).contains("AF", "BC", "DE", "HL", "48", "0x4800");
    }

    @Test
    void thePinsAreNamedWithTheirWidthsAndTheClockHasItsTriangle() {
        List<String> shown = texts(FULL, Map.of(), VisibleState.NONE);

        assertThat(shown).contains("CLK", "RST", "DI[8]", "IRQ[5]", "DMA", "A[16]", "DO[8]", "RD", "WR", "HALT",
                "IACK[5]", "BOOT");
    }

    @Test
    void anAccessServedInsideIsSaidAdentroAndSoIsTheNextOne() {
        GameBoyCoreState writing = GameBoyCoreSamples.afterInside(5, GameBoyCoreSamples.HIGH_RAM_PROGRAM);
        GameBoyCoreState beforeReading = GameBoyCoreSamples.afterInside(7, GameBoyCoreSamples.HIGH_RAM_PROGRAM);

        assertThat(texts(FULL, Map.of(), writing)).contains("WR FF85 ← 3C (adentro)");
        assertThat(texts(FULL, Map.of(), beforeReading)).contains("sigue: RD FF85 (adentro)");
        Messages.initialize(java.util.Locale.ENGLISH);
        assertThat(texts(FULL, Map.of(), writing)).contains("WR FF85 ← 3C (inside)");
    }

    @Test
    void anAccessToTheBusIsNeverSaidAdentro() {
        GameBoyCoreState state = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);

        assertThat(texts(FULL, Map.of(), state)).noneMatch(text -> text.contains("adentro"));
    }

    @Test
    void theBusIsMarkedReleasedOnlyWhileDmaHoldsIt() {
        GameBoyCoreState state = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);

        assertThat(texts(FULL, Map.of(), GameBoyCoreSamples.released(state))).contains("bus suelto: DMA");
        assertThat(texts(FULL, Map.of(), state)).doesNotContain("bus suelto: DMA");
        Messages.initialize(java.util.Locale.ENGLISH);
        assertThat(texts(FULL, Map.of(), GameBoyCoreSamples.released(state))).contains("bus released: DMA");
    }

    @Test
    void anAccessLostDuringDmaAndAnUndefinedDmaAreNotedAsWarnings() {
        GameBoyCoreState state = GameBoyCoreSamples.withDmaWarnings(
                GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM), 0xC000);

        assertThat(texts(FULL, Map.of(), state)).anyMatch(text -> text.contains("DMA sin definir")
                && text.contains("DMA: acceso perdido en C000"));
    }

    @Test
    void aCoreStoppedByTheBusDuringDmaSaysWhere() {
        GameBoyCoreState state = GameBoyCoreSamples.after(1);
        Sm83State stopped = state.state();
        GameBoyCoreState dma = new GameBoyCoreState(new Sm83State(stopped.registers(), false, Sm83State.Mode
                .STOPPED_BY_PROBLEM, new Sm83Problem(Sm83Problem.Kind.BUS_DURING_DMA, 0xFFFF), stopped.instruction(),
                stopped.progress()), 0, state.next(), false, false, false);

        assertThat(texts(FULL, Map.of(), dma)).contains("Detenido", "usó el bus durante el DMA en FFFF");
    }

    @Test
    void theCompactPartKeepsOnlyTheInstructionAndIsShorter() {
        GameBoyCoreState state = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);

        List<String> shown = texts(COMPACT, Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false), state);

        assertThat(shown).contains("INSTRUCCIÓN", "LD SP,FFFE", "RD 0002 → FF");
        assertThat(shown).doesNotContain("REGISTROS", "BANDERAS", "PUNTEROS");
        assertThat(COMPACT.size().height()).isLessThan(FULL.size().height());
    }

    @Test
    void withoutTheBusTheInstructionPanelHasNoBusLine() {
        GameBoyCoreState state = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);

        List<String> shown = texts(FULL, Map.of(GameBoyCoreTypes.SHOW_BUS, false), state);

        assertThat(shown).doesNotContain("BUS", "RD 0002 → FF").contains("LD SP,FFFE");
    }

    @Test
    void aWriteIsSaidAsAWriteAndAnInternalCycleHasNoBus() {
        // CALL 0010 has its 4th cycle internal and its 5th a write (the program ends there: nothing is read after)
        GameBoyCoreState internal = GameBoyCoreSamples.after(11, GameBoyCoreSamples.MOCKUP_PROGRAM);
        GameBoyCoreState write = GameBoyCoreSamples.after(12, GameBoyCoreSamples.MOCKUP_PROGRAM);

        assertThat(texts(FULL, Map.of(), internal)).contains("ciclo interno, sin bus");
        assertThat(texts(FULL, Map.of(), write)).contains("WR FFFD ← 00");
    }

    @Test
    void theBusLineUsesThePinNamesAndADimLineSaysWhatTheNextCycleDoes() {
        GameBoyCoreState reading = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);
        GameBoyCoreState beforeAWrite = GameBoyCoreSamples.after(11, GameBoyCoreSamples.MOCKUP_PROGRAM);
        GameBoyCoreState writing = GameBoyCoreSamples.after(12, GameBoyCoreSamples.MOCKUP_PROGRAM);

        assertThat(texts(FULL, Map.of(), reading)).contains("RD 0002 → FF", "sigue: RD 0003");
        assertThat(texts(FULL, Map.of(), beforeAWrite)).contains("ciclo interno, sin bus", "sigue: WR FFFD ← 00");
        assertThat(texts(FULL, Map.of(), writing)).contains("WR FFFD ← 00", "sigue: WR FFFC ← 0A");
        assertThat(texts(FULL, Map.of(), reading)).noneMatch(text -> text.startsWith("lee ")
                || text.startsWith("escribe "));
    }

    @Test
    void theNextLineIsSaidOnlyWithTheBusAndWhileTheCoreRuns() {
        GameBoyCoreState running = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);

        assertThat(texts(FULL, Map.of(GameBoyCoreTypes.SHOW_BUS, false), running))
                .noneMatch(text -> text.startsWith("sigue"));
        assertThat(texts(FULL, Map.of(), GameBoyCoreSamples.after(1, 0x76)))
                .noneMatch(text -> text.startsWith("sigue"));
        assertThat(texts(FULL, Map.of(), GameBoyCoreSamples.stopped())).noneMatch(text -> text.startsWith("sigue"));
    }

    @Test
    void theNextLineIsInEnglishInEnglish() {
        Messages.initialize(java.util.Locale.ENGLISH);

        assertThat(texts(FULL, Map.of(), GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM)))
                .contains("RD 0002 → FF", "next: RD 0003");
    }

    @Test
    void aStoppedCoreSaysItIsStoppedAndWhyAndLightsNothing() {
        List<String> shown = texts(FULL, Map.of(), GameBoyCoreSamples.stopped());

        assertThat(shown).contains("Detenido", "lectura sin respuesta en 0000");
        assertThat(shown).doesNotContain("BUS");
    }

    @Test
    void aStoppedCoreHasARedOutlineAndARunningOneDoesNot() {
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage stopped = draw(FULL, Map.of(), GameBoyCoreSamples.stopped(), scheme);
            BufferedImage running = draw(FULL, Map.of(), GameBoyCoreSamples.after(2,
                    GameBoyCoreSamples.MOCKUP_PROGRAM), scheme);

            int middle = stopped.getHeight() / 2;
            assertThat(new Color(stopped.getRGB(1, middle))).isEqualTo(scheme.wireConflict());
            assertThat(new Color(running.getRGB(1, middle))).isNotEqualTo(scheme.wireConflict());
        }
    }

    @Test
    void aRegisterThatChangedIsLitWithTheSchemesColourAtPaintTime() {
        GameBoyCoreState state = GameBoyCoreSamples.after(5, GameBoyCoreSamples.MOCKUP_PROGRAM);
        GameBoyCoreState quiet = new GameBoyCoreState(state.state(), 0, state.next(), false, false, false);
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage lit = draw(FULL, Map.of(), state, scheme);
            BufferedImage dim = draw(FULL, Map.of(), quiet, scheme);

            // the cell of A, high half of AF: row 0 of the registers panel
            int x = 62 + 44 + 4;
            int y = (int) GameBoyCoreFace.WIDE_PANELS_TOP + 24 + 3;
            assertThat(new Color(lit.getRGB(x, y))).isEqualTo(scheme.warning());
            assertThat(new Color(dim.getRGB(x, y))).isEqualTo(scheme.background());
        }
    }

    @Test
    void aFlagAtOneIsALampAndAFlagAtZeroIsDark() {
        // CP 48 with A = 48: Z and N set
        GameBoyCoreState state = GameBoyCoreSamples.after(7, GameBoyCoreSamples.MOCKUP_PROGRAM);
        assertThat(state.state().registers().f()).isEqualTo(0xC0);
        ColorScheme scheme = ColorScheme.LIGHT;
        GameBoyCoreState quiet = new GameBoyCoreState(state.state(), 0, state.next(), false, false, false);

        BufferedImage image = draw(FULL, Map.of(), quiet, scheme);

        int lampRow = (int) GameBoyCoreFace.WIDE_PANELS_TOP + 34;
        int zLamp = 62 + 200 + 24;
        int hLamp = zLamp + 2 * 33;
        assertThat(new Color(image.getRGB(zLamp - 4, lampRow))).isEqualTo(scheme.wireOne());
        assertThat(new Color(image.getRGB(hLamp - 4, lampRow))).isEqualTo(scheme.background());
    }

    @Test
    void theColoursFollowTheSchemeAtPaintTimeNotAtConstruction() {
        GameBoyCoreState state = GameBoyCoreSamples.after(2, GameBoyCoreSamples.MOCKUP_PROGRAM);

        BufferedImage light = draw(FULL, Map.of(), state, ColorScheme.LIGHT);
        BufferedImage dark = draw(FULL, Map.of(), state, ColorSchemes.DARK);

        assertThat(light.getRGB(30, 30)).isNotEqualTo(dark.getRGB(30, 30));
    }

    @Test
    void anUndefinedInputIsNamedInTheInstructionPanel() {
        GameBoyCoreState state = GameBoyCoreSamples.after(2, GameBoyCoreSamples.MOCKUP_PROGRAM);
        GameBoyCoreState undefined = new GameBoyCoreState(state.state(), 0, state.next(), true, true, false);

        assertThat(texts(FULL, Map.of(), undefined)).anyMatch(text -> text.contains("CLK sin definir")
                && text.contains("RST sin definir"));
    }

    @Test
    void aHaltedCoreSaysItWaits() {
        GameBoyCoreState state = GameBoyCoreSamples.after(1, 0x76);

        assertThat(texts(FULL, Map.of(), state)).contains("en espera de una interrupción (HALT)");
    }

    @Test
    void turnedAQuarterItKeepsEveryPanelAndNoTextIsEverMirrored() {
        GameBoyCoreState state = GameBoyCoreSamples.after(3, GameBoyCoreSamples.MOCKUP_PROGRAM);
        List<Orientation> unmirrored = Orientation.all().stream().filter(orientation -> !orientation.mirrored())
                .toList();

        assertThat(MirroredPainting.assertTextsReadableIn(PAINTERS, FULL, Map.of(), state, unmirrored)).isPositive();
        List<String> turned = MirroredPainting.painted(PAINTERS, FULL, Map.of(), state,
                Orientation.all().stream().filter(orientation -> !orientation.mirrored()
                        && orientation.rotation().quarterTurns() == 1).findFirst().orElseThrow()).glyphRuns()
                .stream().map(GlyphRecordingGraphics.GlyphRun::text).toList();
        assertThat(turned).contains("LD SP,FFFE", "INSTRUCCIÓN", "REGISTROS", "BANDERAS", "PUNTEROS");
    }

    @Test
    void thePaletteIconWithoutStateShowsTheCoreAfterAReset() {
        List<String> shown = texts(FULL, Map.of(), VisibleState.NONE);

        assertThat(shown).contains("INSTRUCCIÓN", "0000", "—");
    }

    @Test
    void theEnglishTextsAreUsedInEnglish() {
        Messages.initialize(java.util.Locale.ENGLISH);
        GameBoyCoreState state = GameBoyCoreSamples.after(2, GameBoyCoreSamples.MOCKUP_PROGRAM);

        assertThat(texts(FULL, Map.of(), state)).contains("INSTRUCTION", "REGISTERS", "FLAGS", "POINTERS",
                "RD 0001 → FE");
    }

    @Test
    void aFlagThatWentOutThisCycleGetsALitRim() {
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage quiet = lampImage(false, scheme);
            BufferedImage wentOut = lampImage(true, scheme);
            Color rim = new Color(wentOut.getRGB(LAMP_IMAGE_CENTER + 7, LAMP_IMAGE_CENTER), true);

            assertThat(wentOut.getRGB(LAMP_IMAGE_CENTER + 7, LAMP_IMAGE_CENTER))
                    .isNotEqualTo(quiet.getRGB(LAMP_IMAGE_CENTER + 7, LAMP_IMAGE_CENTER));
            assertThat(distance(rim, GameBoyCorePanels.lit(scheme)))
                    .isLessThan(distance(rim, GameBoyCorePanels.dim(scheme)));
        }
    }

    private static final int LAMP_IMAGE_CENTER = 20;

    private static BufferedImage lampImage(boolean changed, ColorScheme scheme) {
        BufferedImage image = new BufferedImage(2 * LAMP_IMAGE_CENTER, 2 * LAMP_IMAGE_CENTER,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(scheme.componentFill());
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            GameBoyCorePanels.lamp(graphics, LAMP_IMAGE_CENTER, LAMP_IMAGE_CENTER, false, changed, scheme);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static int distance(Color first, Color second) {
        return Math.abs(first.getRed() - second.getRed()) + Math.abs(first.getGreen() - second.getGreen())
                + Math.abs(first.getBlue() - second.getBlue());
    }
}
