package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** What the core says of its instructions (spec 2026-12-23-botones-cpu-design §2). */
class GameBoyCoreInstructionProgressTest {

    private static final long LIMIT = 64L * 1024 * 1024;

    private static InstructionProgress progress(GameBoyRig rig) {
        return rig.engine().instructionProgress(GameBoyRig.CPU).orElseThrow();
    }

    /** The numbers (from 1) of the edges, of {@code count}, at which an instruction began. */
    private static List<Integer> beginnings(GameBoyRig rig, int count) {
        List<Integer> began = new ArrayList<>();
        for (int edge = 1; edge <= count; edge++) {
            long before = progress(rig).begun();
            rig.edge();
            assertThat(progress(rig).begun()).isEqualTo(before + (progress(rig).beganAtLastEdge() ? 1 : 0));
            if (progress(rig).beganAtLastEdge()) {
                began.add(edge);
            }
        }
        return began;
    }

    @Test
    void anInstructionBeginsAtItsFirstCycleWhateverItsLength() {
        // NOP (1) · LD A,n (2) · LD BC,nn (3) · LD (nn),SP (5) · JP (4) · LD SP,nn (3) · CALL (6) · SWAP A (CB, 2)
        // and a jump to itself (3)
        GameBoyRig rig = new GameBoyRig(Map.of(), "00 3E 05 01 34 12 08 00 C0 C3 0C 00 31 00 D0 CD 13 00 00 "
                + "CB 37 18 FE", true);

        assertThat(progress(rig)).isEqualTo(new InstructionProgress(0, false, false));
        assertThat(beginnings(rig, 35)).containsExactly(1, 2, 4, 7, 12, 16, 19, 25, 27, 30, 33);
    }

    @Test
    void servingAnInterruptIsOneInstruction() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "31 00 D0 FB 00 00 00 00 00 00", true);
        rig.edges(5);
        rig.set("irq", Value.of(5, 1));
        List<Boolean> beganWhileServing = new ArrayList<>();
        for (int edge = 0; edge < 12; edge++) {
            rig.edge();
            if (rig.shown().state().servedInterrupt() != 0) {
                beganWhileServing.add(progress(rig).beganAtLastEdge());
            }
        }

        assertThat(beganWhileServing).containsExactly(true, false, false, false, false);
    }

    @Test
    void whileHaltWaitsNothingBeginsUntilSomethingWakesIt() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "76 00 00 00", true);

        assertThat(beginnings(rig, 10)).containsExactly(1);
        rig.set("irq", Value.of(5, 1));
        // the cycle announced before IRQ still waits, the next one wakes: neither begins anything
        assertThat(beginnings(rig, 4)).containsExactly(3, 4);
    }

    @Test
    void withRstNothingBeginsAndTheFirstCycleAfterItDoes() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "01 34 12 18 FE", true);
        rig.edges(2);
        rig.set("rst", Value.ONE);

        assertThat(beginnings(rig, 3)).isEmpty();
        assertThat(progress(rig)).isEqualTo(new InstructionProgress(1, false, false));
        rig.set("rst", Value.ZERO);
        assertThat(beginnings(rig, 1)).containsExactly(1);
    }

    @Test
    void stoppedByAProblemItBeginsNothingMoreUntilRst() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "00 D3 00", true);

        assertThat(beginnings(rig, 6)).containsExactly(1, 2);
        assertThat(progress(rig)).isEqualTo(new InstructionProgress(2, false, true));
        rig.set("rst", Value.ONE);
        rig.edge();
        assertThat(progress(rig).stopped()).isFalse();
    }

    @Test
    void theHistoryGivesTheCountBack() {
        GameBoyRig rig = new GameBoyRig(Map.of(), "00 01 34 12 18 FE", true);
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, LIMIT);
        rig.edges(3);
        InstructionProgress middle = progress(rig);
        long time = rig.engine().now();
        rig.engine().advance(1); // the next input is never at the time of a moment
        rig.edges(12);

        rig.engine().goToTime(time);

        assertThat(progress(rig)).isEqualTo(middle);
    }
}
