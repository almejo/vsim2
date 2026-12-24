package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.component.standard.Cpu6502Types;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The approved drawing of the «CPU 6502 (W65C02S)» (mockup 2026-12-24), in every turn, form and language. */
class Cpu6502PainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType TYPE = StandardComponentTypes.registry()
            .require(StandardComponentTypes.CPU_6502);
    private static final int RESET = Cpu6502Samples.RESET;
    private static final int[] PROGRAM = Cpu6502Samples.PROGRAM;

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<GlyphRecordingGraphics.GlyphRun> runs(Map<String, Object> parameters, VisibleState state,
                                                              Orientation orientation) {
        return MirroredPainting.painted(PAINTERS, TYPE.specializedFor(parameters), parameters, state, orientation)
                .glyphRuns();
    }

    private static List<String> texts(VisibleState state) {
        return texts(Map.of(), state);
    }

    private static List<String> texts(Map<String, Object> parameters, VisibleState state) {
        return runs(parameters, state, Orientation.UPRIGHT).stream().map(GlyphRecordingGraphics.GlyphRun::text)
                .toList();
    }

    @Test
    void theResetSaysHowItFindsWhereToStart() {
        assertThat(texts(Cpu6502Samples.after(6, PROGRAM))).contains("CPU 6502 (W65C02S)", "Reinicio",
                "vector de reinicio → ··00", "RWB=1  FFFC → 00", "sigue: RWB=1  FFFD");
        assertThat(texts(Cpu6502Samples.after(RESET, PROGRAM))).contains("vector de reinicio → 8000",
                "sigue: RWB=1  8000");
    }

    @Test
    void theAddressOfAnInstructionIsPutTogetherByteByByte() {
        int store = RESET + 2 + 2 + 2;
        assertThat(texts(Cpu6502Samples.after(store + 1, PROGRAM))).contains("8005", "absoluto");
        assertThat(texts(Cpu6502Samples.after(store + 2, PROGRAM))).contains("absoluto → ··00");
        assertThat(texts(Cpu6502Samples.after(store + 3, PROGRAM))).contains("STA $6000", "absoluto → 6000",
                "sigue: RWB=0  6000 ← 48");
        assertThat(texts(Cpu6502Samples.after(store + 4, PROGRAM))).contains("RWB=0  6000 ← 48");
    }

    @Test
    void aDroppedReadIsSaidUnusedAndABranchSaysItsJump() {
        assertThat(texts(Cpu6502Samples.after(RESET + 4, PROGRAM))).contains("TXS", "sin operando", "no se usa");
        assertThat(texts(Cpu6502Samples.after(RESET + 13, PROGRAM))).contains("BRA $8008", "relativo −2 → 8008");
    }

    @Test
    void theRegistersAndTheWholeStatusAreShown() {
        assertThat(texts(Cpu6502Samples.after(RESET + 6, PROGRAM))).contains("REGISTROS", "BANDERAS", "A", "X", "Y",
                "PC", "S", "48", "01", "FF", "8005", "P 34", "N", "V", "D", "I", "Z", "C");
    }

    @Test
    void theStatesWhereNothingGoesOnSayWhatWouldWakeIt() {
        Cpu6502State running = Cpu6502Samples.after(RESET + 1, PROGRAM);
        assertThat(texts(Cpu6502Samples.stopped())).contains("Detenida", "lectura sin respuesta en 8000");
        assertThat(texts(Cpu6502Samples.after(RESET + 5, 0xCB, 0xEA))).contains("WAI", "Esperando una interrupción",
                "sigue con IRQB en 0 o al bajar NMIB");
        assertThat(texts(Cpu6502Samples.after(RESET + 5, 0xDB, 0xEA))).contains("STP", "Parada (STP)",
                "solo RESB en 0 la hace partir");
        assertThat(texts(Cpu6502Samples.withEveryNote(running))).contains("En pausa: RDY está en 0",
                "repite RWB=1  8001", "bus suelto: BE en 0 · RDY sin definir · NMIB sin definir");
    }

    @Test
    void aCycleDoneWithTheBusLetGoSaysThatItWasNotOnTheBus() {
        Cpu6502State shown = Cpu6502Samples.after(RESET + 1, PROGRAM);
        assertThat(texts(shown)).doesNotContain("no salió al bus");
        assertThat(texts(new Cpu6502State(shown.state(), shown.changed(), shown.next(), false, true, false, List.of())))
                .contains("RWB=1  8000 → A2", "no salió al bus");
    }

    @Test
    void theSettingsTakeOutTheRegistersOrTheBusAndAddTheFourPins() {
        Cpu6502State state = Cpu6502Samples.after(RESET + 1, PROGRAM);
        assertThat(texts(Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false), state)).doesNotContain("REGISTROS")
                .contains("RWB=1  8000 → A2");
        assertThat(texts(Map.of(GameBoyCoreTypes.SHOW_BUS, false), state)).contains("REGISTROS")
                .noneMatch(text -> text.startsWith("RWB=") || text.startsWith("sigue"));
        assertThat(texts(state)).contains("PHI2", "RESB", "A[16]", "D[8]", "RWB", "SYNC").doesNotContain("SOB");
        assertThat(texts(Map.of(Cpu6502Types.ALL_PINS, true), state)).contains("SOB", "BE", "VPB", "MLB");
    }

    @Test
    void noTextIsOverAnotherOrOutsideTheBodyInAnyTurnFormOrLanguage() {
        Cpu6502State running = Cpu6502Samples.after(RESET + 4, PROGRAM);
        List<Cpu6502State> states = List.of(running, Cpu6502Samples.stopped(), Cpu6502Samples.after(6, PROGRAM),
                Cpu6502Samples.after(RESET + 13, PROGRAM), Cpu6502Samples.after(RESET + 5, 0xCB, 0xEA),
                Cpu6502Samples.withEveryNote(running), Cpu6502Samples.withEveryNote(Cpu6502Samples.stopped()));
        for (Locale locale : List.of(Messages.SPANISH, Locale.ENGLISH)) {
            Messages.initialize(locale);
            for (boolean registers : List.of(true, false)) {
                for (boolean bus : List.of(true, false)) {
                    Map<String, Object> parameters = Map.of(GameBoyCoreTypes.SHOW_REGISTERS, registers,
                            GameBoyCoreTypes.SHOW_BUS, bus, Cpu6502Types.ALL_PINS, true);
                    states.forEach(state -> assertClean(parameters, state));
                }
            }
        }
    }

    private static void assertClean(Map<String, Object> parameters, Cpu6502State state) {
        for (Orientation orientation : Orientation.all()) {
            List<GlyphRecordingGraphics.GlyphRun> runs = runs(parameters, state, orientation);
            Rectangle2D body = MirroredPainting.placedBox(TYPE.specializedFor(parameters), parameters, orientation);
            for (int first = 0; first < runs.size(); first++) {
                Rectangle2D box = runs.get(first).screenBounds();
                String what = "«%s» with %s in %s".formatted(runs.get(first).text(), parameters, orientation);
                assertThat(runs.get(first).upright()).as(what).isTrue();
                assertThat(body.contains(box)).as(what + " inside the body").isTrue();
                assertThat(runs.subList(first + 1, runs.size())).as(what + " over another")
                        .noneMatch(other -> other.screenBounds().intersects(box));
            }
        }
    }
}
