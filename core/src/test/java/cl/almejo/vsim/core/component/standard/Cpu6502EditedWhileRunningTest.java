package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState.Cpu6502State;
import cl.almejo.vsim.core.component.VisibleState.Cpu6502State.Register;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Editing the part while a program runs: showing or hiding its registers or its extra pins does not disturb it. */
class Cpu6502EditedWhileRunningTest {

    private static final int RESET_CYCLES = 7;
    private static final int CYCLES = 120;
    private static final int HALF_CYCLE = 50;
    private static final long HISTORY_BYTES = 64L * 1024 * 1024;
    /** INC $10 · LDA $10 · STA $11 · PHA · PLA · BRA to the start: an edit meets reads, writes and the stack. */
    private static final String COUNTING = "E6 10 A5 10 85 11 48 68 80 F6";
    private static final Map<String, Object> ALL_PINS = Map.of(Cpu6502Types.ALL_PINS, true);
    /** What the part is changed to, one after the other: registers or not, with every pin or not. */
    private static final List<Map<String, Object>> LOOKS = List.of(
            Map.of(Cpu6502Types.ALL_PINS, true, GameBoyCoreTypes.SHOW_REGISTERS, false),
            Map.of(GameBoyCoreTypes.SHOW_REGISTERS, false), Map.of(), ALL_PINS);

    private static Cpu6502Rig started() {
        Cpu6502Rig rig = new Cpu6502Rig(COUNTING);
        rig.cycles(RESET_CYCLES);
        return rig;
    }

    private static void assertSame(Cpu6502Rig edited, Cpu6502Rig alone, String when) {
        assertThat(edited.shown()).as(when).isEqualTo(alone.shown());
        assertThat(edited.engine().instructionProgress(Cpu6502Rig.CPU)).as(when)
                .isEqualTo(alone.engine().instructionProgress(Cpu6502Rig.CPU));
        for (String net : List.of("A", "D", "RWB", "SYNC")) {
            assertThat(edited.net(net)).as("%s, %s", net, when).isEqualTo(alone.net(net));
        }
    }

    /** {@code after} units after the {@code edge} of PHI2: at it, with its outputs, and once they all arrived. */
    @ParameterizedTest
    @CsvSource({"rise,0", "rise,1", "rise,2", "rise,20", "fall,0", "fall,1", "fall,2", "fall,20"})
    void aChangeOfLookDoesNotDisturbTheProgram(String edge, int after) {
        Cpu6502Rig edited = started();
        Cpu6502Rig alone = started();
        List<Cpu6502Rig> both = List.of(edited, alone);
        for (int cycle = 0; cycle < CYCLES; cycle++) {
            for (Value level : List.of(Value.ONE, Value.ZERO)) {
                for (Cpu6502Rig rig : both) {
                    rig.engine().setInput("PHI2", level);
                    rig.engine().advance(after);
                }
                if (level.equals("rise".equals(edge) ? Value.ONE : Value.ZERO)) {
                    edited.change(LOOKS.get(cycle % LOOKS.size()));
                }
                assertSame(edited, alone, "at the edit of cycle " + cycle);
                for (int unit = 1; unit <= 3; unit++) {
                    both.forEach(rig -> rig.engine().advance(1));
                    assertSame(edited, alone, unit + " after the edit of cycle " + cycle);
                }
                both.forEach(rig -> rig.engine().advance(HALF_CYCLE));
            }
        }

        assertThat(alone.ram(0x11)).isGreaterThan(3);
        assertThat(edited.ram(0x11)).isEqualTo(alone.ram(0x11));
        assertThat(edited.clashes()).isZero();
    }

    /** NMIB fell and the CPU has not looked yet: it still serves it after the change. */
    @Test
    void anNmiSeenBeforeTheChangeIsServedAfterIt() {
        Cpu6502Rig edited = started();
        Cpu6502Rig alone = started();
        for (Cpu6502Rig rig : List.of(edited, alone)) {
            rig.pulse("NMIB");
        }
        edited.change(LOOKS.get(1));
        for (Cpu6502Rig rig : List.of(edited, alone)) {
            rig.cycles(12);
        }

        assertThat(alone.shown().value(Register.PC)).isGreaterThanOrEqualTo(0xA000);
        assertSame(edited, alone, "after the NMI");
    }

    @Test
    void theExtraPinsShownWorkAtOnce() {
        Cpu6502Rig rig = started();
        rig.change(LOOKS.get(1));
        rig.set("BE", Value.ZERO);
        assertThat(rig.net("A").isFullyHighImpedance()).isFalse();

        rig.change(ALL_PINS);

        assertThat(rig.net("A").isFullyHighImpedance()).isTrue();
        assertThat(rig.net("VPB")).isEqualTo(Value.ONE);
        assertThat(rig.net("MLB")).isEqualTo(Value.ONE);
    }

    @Test
    void theHistoryAfterTheChangeGoesBackToEachInstant() {
        Cpu6502Rig rig = started();
        rig.engine().setHistoryEnabled(true, HISTORY_BYTES);
        rig.change(LOOKS.get(1));
        long changed = rig.engine().now();
        Cpu6502State atTheChange = rig.shown();
        rig.engine().advance(1); // the next input is never at the time of a moment
        rig.cycles(30);
        long end = rig.engine().now();
        Cpu6502State atTheEnd = rig.shown();

        assertThat(rig.engine().goToTime(changed)).isPresent();
        assertThat(rig.shown()).isEqualTo(atTheChange).isNotEqualTo(atTheEnd);
        assertThat(rig.engine().goToTime(end)).isPresent();
        assertThat(rig.shown()).isEqualTo(atTheEnd);
    }
}
