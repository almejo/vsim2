package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Editing the Núcleo while a whole console runs: what only changes its look does not disturb the program. */
class GameBoyCoreEditedWhileRunningTest {

    private static final String CORE = GameBoyConsoleRig.CORE;
    private static final int CYCLES = 900;
    private static final int CYCLES_PER_CHANGE = 3;
    private static final int HALF_CYCLE = 50;
    private static final long HISTORY_BYTES = 64L * 1024 * 1024;

    private static GameBoyConsoleRig console(byte[] program, int warmUp) {
        GameBoyConsoleRig rig = GameBoyConsoleRig.loose(program, GameBoyCoreTypes.READ_FF);
        rig.edges(warmUp);
        return rig;
    }

    private static void showRegisters(GameBoyConsoleRig rig, boolean shown) {
        rig.change(CORE, GameBoyCoreTypes.SHOW_REGISTERS, shown);
    }

    private static GameBoyCoreState shown(GameBoyConsoleRig rig) {
        return (GameBoyCoreState) rig.engine().snapshot().componentState(CORE);
    }

    private static void assertSame(GameBoyConsoleRig edited, GameBoyConsoleRig alone, String when) {
        assertThat(shown(edited)).as(when).isEqualTo(shown(alone));
        assertThat(edited.engine().instructionProgress(CORE)).as(when)
                .isEqualTo(alone.engine().instructionProgress(CORE));
        for (String net : List.of("A", "DO", "DI", "RD", "WR", "DMA", "IRQ", "IACK", "BOOT")) {
            assertThat(edited.net(net)).as("%s, %s", net, when).isEqualTo(alone.net(net));
        }
    }

    /** {@code after} units after the edge: at it, with its outputs, and once they all arrived. */
    private static void assertGoesOn(byte[] program, int warmUp, int after) {
        GameBoyConsoleRig alone = console(program, warmUp);
        GameBoyConsoleRig edited = console(program, warmUp);
        List<GameBoyConsoleRig> both = List.of(edited, alone);
        for (int cycle = 0; cycle < CYCLES; cycle++) {
            for (GameBoyConsoleRig rig : both) {
                rig.engine().setInput(GameBoyConsoleRig.CLOCK, Value.ONE);
                rig.engine().advance(after);
            }
            if (cycle % CYCLES_PER_CHANGE == 0) {
                showRegisters(edited, cycle / CYCLES_PER_CHANGE % 2 != 0);
            }
            assertSame(edited, alone, "at the edit of cycle " + cycle);
            for (int unit = 1; unit <= 3; unit++) {
                both.forEach(rig -> rig.engine().advance(1));
                assertSame(edited, alone, unit + " after the edit of cycle " + cycle);
            }
            for (GameBoyConsoleRig rig : both) {
                rig.engine().advance(HALF_CYCLE);
                rig.set(GameBoyConsoleRig.CLOCK, Value.ZERO);
            }
        }
        assertThat(edited.ram()).isEqualTo(alone.ram());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 20})
    void showingOrHidingTheRegistersDoesNotDisturbAProgramWithInterrupts(int after) {
        assertGoesOn(DmgCpuPrograms.timer("05"), 200, after);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 20})
    void norOneWhoseBusTheVideoTakes(int after) {
        assertGoesOn(DmgCpuPrograms.directMemoryAccess("C1", "2C"), 2_500, after);
    }

    @Test
    void theHistoryAfterTheChangeGoesBackToEachInstant() {
        GameBoyConsoleRig rig = console(DmgCpuPrograms.timer("05"), 200);
        rig.engine().setHistoryEnabled(true, HISTORY_BYTES);
        showRegisters(rig, false);
        long changed = rig.engine().now();
        GameBoyCoreState atTheChange = shown(rig);
        rig.engine().advance(1); // the next input is never at the time of a moment
        rig.edges(30);
        long end = rig.engine().now();
        GameBoyCoreState atTheEnd = shown(rig);

        assertThat(rig.engine().goToTime(changed)).isPresent();
        assertThat(shown(rig)).isEqualTo(atTheChange).isNotEqualTo(atTheEnd);
        assertThat(rig.engine().goToTime(end)).isPresent();
        assertThat(shown(rig)).isEqualTo(atTheEnd);
    }

    @Test
    void anotherStartIsAnotherCoreAndStartsAgain() {
        GameBoyConsoleRig rig = console(DmgCpuPrograms.timer("05"), 200);

        rig.change(CORE, GameBoyCoreTypes.BOOT, GameBoyCoreTypes.BOOT_FROM_ZERO);

        assertThat(shown(rig).state().registers().pc()).isZero();
        assertThat(rig.net("BOOT")).isEqualTo(Value.ONE);
    }
}
