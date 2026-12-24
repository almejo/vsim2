package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.RiscvCoreState;
import cl.almejo.vsim.core.component.CpuButtonsParameter;
import cl.almejo.vsim.core.component.standard.RiscvCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.computer.riscv.Rv32Inputs;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The approved drawing of the «CPU RISC-V» (mockup 2026-12-23): panels, bus lines, compact, stopped and waiting. */
class RiscvCorePainterTest {

    private static final PainterRegistry PAINTERS = PainterRegistry.standard();
    private static final ComponentType FULL = StandardComponentTypes.registry()
            .require(StandardComponentTypes.RISCV_CORE);
    private static final ComponentType COMPACT = FULL.specializedFor(Map.of(RiscvCoreTypes.SHOW_REGISTERS, false));

    @AfterEach
    void backToSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<String> texts(ComponentType type, Map<String, Object> parameters, VisibleState state) {
        return MirroredPainting.painted(PAINTERS, type, parameters, state, Orientation.UPRIGHT).glyphRuns().stream()
                .map(GlyphRecordingGraphics.GlyphRun::text).toList();
    }

    /** In the middle of «sb a0,0(a1)»: its word arrived and the write is on the pins. */
    private static RiscvCoreState storing() {
        return RiscvCoreSamples.after(4, RiscvCoreSamples.MOCKUP_PROGRAM);
    }

    @Test
    void theFullPartHasItsPanelsThePinsAndAllThirtyTwoRegisters() {
        List<String> shown = texts(FULL, Map.of(), storing());

        assertThat(shown).contains("CPU RISC-V (RV32IMAC)", "INSTRUCCIÓN", "REGISTROS", "ESTADO", "BUS", "CLK", "RST",
                "DI[32]", "EXT", "TMR", "SFT", "A[32]", "DO[32]", "RD", "WR[4]", "HALT", "zero", "ra", "sp", "t6",
                "PC", "Modo", "máquina", "INT");
        assertThat(shown).contains("00010000", "00000048");
    }

    @Test
    void theInstructionPanelSaysTheInstructionTheAccessAndTheNextOne() {
        assertThat(texts(FULL, Map.of(), storing())).contains("0000000C", "sb a0,0(a1)",
                "RD 0000000C → 00A58023", "sigue: WR 10000000 ← 48");

        assertThat(texts(FULL, Map.of(), RiscvCoreSamples.after(5, RiscvCoreSamples.MOCKUP_PROGRAM)))
                .contains("sb a0,0(a1)", "WR 10000000 ← 48", "sigue: RD 00000010");
    }

    @Test
    void aCompressedInstructionIsMarkedAndAnInterruptIsNamed() {
        assertThat(texts(FULL, Map.of(), RiscvCoreSamples.after(11, RiscvCoreSamples.MOCKUP_PROGRAM))).contains("C");
    }

    @Test
    void stoppedByATrapItSaysWhichWhereAndThatThereIsNoHandler() {
        List<String> shown = texts(FULL, Map.of(), RiscvCoreSamples.after(1, RiscvCoreSamples.ECALL_PROGRAM));

        assertThat(shown).contains("Detenida: ecall en 00000000");
        assertThat(String.join(" ", shown)).contains("mtvec");
        assertThat(shown).doesNotContain("BUS");
    }

    @Test
    void stoppedByAnUnansweredReadItSaysSoWithTheAddress() {
        assertThat(texts(FULL, Map.of(), RiscvCoreSamples.unanswered()))
                .contains("Detenida: sin respuesta en 00000000");
    }

    @Test
    void waitingInWfiSaysSo() {
        assertThat(texts(FULL, Map.of(), RiscvCoreSamples.after(2, RiscvCoreSamples.WAIT_PROGRAM)))
                .contains("en espera de una interrupción (WFI)");
    }

    @Test
    void theRequestsAndUndefinedInputsAreSeen() {
        assertThat(texts(FULL, Map.of(), RiscvCoreSamples.after(3, new Rv32Inputs(false, true, false),
                RiscvCoreSamples.MOCKUP_PROGRAM))).contains("EXT", "TMR", "SFT");
        assertThat(String.join(" ", texts(FULL, Map.of(), RiscvCoreSamples.withEveryWarning(storing()))))
                .contains("CLK sin definir", "RST sin definir", "EXT sin definir", "TMR sin definir",
                        "SFT sin definir");
    }

    @Test
    void withoutRegistersItKeepsTheInstructionAndTheState() {
        Map<String, Object> compact = Map.of(RiscvCoreTypes.SHOW_REGISTERS, false);

        assertThat(texts(COMPACT, compact, storing())).contains("INSTRUCCIÓN", "ESTADO")
                .doesNotContain("REGISTROS", "zero");
    }

    @Test
    void withoutTheBusItHasNoBusLines() {
        assertThat(texts(FULL, Map.of(RiscvCoreTypes.SHOW_BUS, false), storing()))
                .noneMatch(text -> text.contains("sigue") || text.startsWith("RD "));
    }

    @Test
    void theEnglishFaceSaysItInEnglish() {
        Messages.initialize(Locale.ENGLISH);

        assertThat(texts(FULL, Map.of(), storing())).contains("INSTRUCTION", "REGISTERS", "STATE",
                "next: WR 10000000 ← 48", "Mode", "machine");
    }

    @Test
    void thePartWithNobodySimulatingItShowsAResetProcessor() {
        assertThat(texts(FULL, Map.of(), VisibleState.NONE)).contains("sigue: RD 00000000", "—");
    }

    @Test
    void theButtonsHaveARowUnlessTheyAreHiddenAndAStoppedProcessorSaysSoToThem() {
        RiscvCorePainter painter = new RiscvCorePainter();

        assertThat(painter.buttonsRow(FULL, Map.of(), 608, 400)).hasValueSatisfying(row ->
                assertThat(row.getMaxX()).isLessThanOrEqualTo(608 - 62));
        assertThat(painter.buttonsRow(FULL, Map.of(), 400, 608)).hasValueSatisfying(row ->
                assertThat(row.getMaxX()).isLessThanOrEqualTo(400));
        assertThat(painter.buttonsRow(FULL, Map.of(CpuButtonsParameter.SHOW_BUTTONS.name(), false), 608, 400))
                .isEmpty();
        assertThat(painter.stopped(RiscvCoreSamples.after(1, RiscvCoreSamples.ECALL_PROGRAM))).isTrue();
        assertThat(painter.stopped(storing())).isFalse();
    }
}
