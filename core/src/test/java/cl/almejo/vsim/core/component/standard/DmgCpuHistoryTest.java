package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.VisibleState.DmgCpuState;
import cl.almejo.vsim.core.computer.gameboy.GameBoyDma;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás» with the DMG-CPU: going back to any cycle shows what it showed, and going on does the same again. */
class DmgCpuHistoryTest {

    private static final long LIMIT = 256L * 1024 * 1024;
    private static final int EVENTS_PER_PHOTO = 8;
    private static final List<String> PINS = List.of("A", "DO", "RD", "WR", "CS", "D", "WE", "INI");

    /** What one instant of the chip looks like, the problems too. */
    private record Moment(long time, DmgCpuState state, List<Value> pins, InstructionProgress progress,
                          List<Object> problems) {
    }

    private static Moment momentOf(GameBoyConsoleRig rig) {
        return new Moment(rig.engine().now(),
                (DmgCpuState) rig.engine().snapshot().componentState(GameBoyConsoleRig.CHIP),
                PINS.stream().map(rig::net).toList(),
                rig.engine().instructionProgress(GameBoyConsoleRig.CHIP).orElseThrow(),
                List.copyOf(rig.engine().snapshot().problems()));
    }

    /** The console with the history on, from the write that asks for its first DMA. */
    private static GameBoyConsoleRig recordedFromADma() {
        GameBoyConsoleRig rig = GameBoyConsoleRig.chip(DmgCpuPrograms.directMemoryAccess("C1", "2C"),
                GameBoyCoreTypes.READ_FF);
        for (int edge = 0; edge < 8_000 && momentOf(rig).state().video().video().dma().equals(GameBoyDma.IDLE);
                edge++) {
            rig.edge();
        }
        return recorded(rig);
    }

    /** The console of a timer that interrupts every 64 cycles, with the history on. */
    private static GameBoyConsoleRig recordedWithInterrupts() {
        GameBoyConsoleRig rig = GameBoyConsoleRig.chip(DmgCpuPrograms.timer("05"), GameBoyCoreTypes.READ_FF);
        rig.edges(200);
        return recorded(rig);
    }

    private static GameBoyConsoleRig recorded(GameBoyConsoleRig rig) {
        rig.engine().setEventsPerPhoto(EVENTS_PER_PHOTO);
        rig.engine().setHistoryEnabled(true, LIMIT);
        rig.engine().advance(1);
        return rig;
    }

    private static List<Moment> run(GameBoyConsoleRig rig, int edges) {
        List<Moment> moments = new ArrayList<>();
        for (int edge = 0; edge < edges; edge++) {
            rig.engine().advance(1); // the next input is never at the time of a moment
            rig.edge();
            moments.add(momentOf(rig));
        }
        return moments;
    }

    private static void assertEachMomentComesBack(GameBoyConsoleRig rig, List<Moment> moments) {
        for (int index = moments.size() - 1; index >= 0; index--) {
            assertThat(rig.engine().goToTime(moments.get(index).time())).isPresent();
            assertThat(momentOf(rig)).as("back to cycle %d", index).isEqualTo(moments.get(index));
        }
        for (int index = 0; index < moments.size(); index++) {
            assertThat(rig.engine().goToTime(moments.get(index).time())).isPresent();
            assertThat(momentOf(rig)).as("forward to cycle %d", index).isEqualTo(moments.get(index));
        }
    }

    @Test
    void goingBackAndForwardAtEveryCycleOfADma() {
        GameBoyConsoleRig rig = recordedFromADma();

        List<Moment> moments = run(rig, 260);

        assertThat(moments.stream().map(moment -> moment.state().video().video().dma().copied()).distinct().count())
                .as("every step of the copy").isGreaterThanOrEqualTo(160);
        assertEachMomentComesBack(rig, moments);
    }

    @Test
    void goingBackAndForwardAtEveryCycleOfAnInterrupt() {
        GameBoyConsoleRig rig = recordedWithInterrupts();

        List<Moment> moments = run(rig, 160);

        assertThat(moments).anyMatch(moment -> moment.state().core().interruptTaken() != 0);
        assertEachMomentComesBack(rig, moments);
    }

    @Test
    void goingBackAndRunningAgainFromTheMiddleOfADmaDoesTheSame() {
        GameBoyConsoleRig rig = recordedFromADma();
        List<Moment> moments = run(rig, 260);
        int middle = 0;
        while (moments.get(middle).state().video().video().dma().copied() != 80) {
            middle++;
        }

        rig.engine().goToTime(moments.get(middle).time());
        List<Moment> again = run(rig, moments.size() - middle - 1);

        assertThat(again).isEqualTo(moments.subList(middle + 1, moments.size()));
    }

    @Test
    void goingBackAndRunningAgainFromEachCycleOfAnInterruptDoesTheSame() {
        GameBoyConsoleRig rig = recordedWithInterrupts();
        List<Moment> moments = run(rig, 80);

        for (int start = moments.size() - 6; start >= 0; start--) {
            rig.engine().goToTime(moments.get(start).time());
            assertThat(run(rig, 5)).as("from cycle %d", start).isEqualTo(moments.subList(start + 1, start + 6));
        }
    }
}
