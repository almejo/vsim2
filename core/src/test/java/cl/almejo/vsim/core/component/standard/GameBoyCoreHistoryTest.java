package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás» with the core: going back to any cycle, mid-instruction too, shows what that cycle showed. */
class GameBoyCoreHistoryTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final String PROGRAM = "3E 48 21 00 80 77 3E 00 7E CD 10 00 18 FE";

    /** What one instant of the rig looks like. */
    private record Moment(long time, VisibleState.GameBoyCoreState core, List<Long> pins) {
    }

    private static Moment momentOf(GameBoyRig rig) {
        return new Moment(rig.engine().now(), rig.shown(), List.of(rig.net("address").bits(),
                rig.net("read").bits(), rig.net("write").bits(), rig.net("dataOut").bits(), rig.net("halt").bits(),
                rig.net("iack").bits()));
    }

    @Test
    void goingBackToEachCycleShowsWhatItShowed() {
        GameBoyRig rig = new GameBoyRig(Map.of(), PROGRAM, true);
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, LIMIT);
        List<Moment> moments = new ArrayList<>();
        moments.add(momentOf(rig));
        for (int edge = 0; edge < 20; edge++) {
            rig.engine().advance(1); // the next input is never at the time of a moment
            rig.edge();
            moments.add(momentOf(rig));
        }

        for (int index = moments.size() - 1; index >= 0; index--) {
            Moment expected = moments.get(index);
            assertThat(rig.engine().goToTime(expected.time())).isPresent();
            assertThat(momentOf(rig)).as("cycle %d", index).isEqualTo(expected);
        }
    }

    @Test
    void goingBackAndForwardAgainRunsTheSameProgram() {
        GameBoyRig rig = new GameBoyRig(Map.of(), PROGRAM, true);
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, LIMIT);
        rig.edges(9);
        Moment middle = momentOf(rig);
        rig.engine().advance(1); // the next input is never at the time of a moment
        rig.edges(10);
        Moment end = momentOf(rig);

        rig.engine().goToTime(middle.time());
        assertThat(momentOf(rig)).isEqualTo(middle);
        rig.engine().goToTime(end.time());

        assertThat(momentOf(rig)).isEqualTo(end);
    }

    @Test
    void goingBackToEachCycleAcrossADmaShowsWhatItShowedHighRamIncluded() {
        // LD A,3C · LDH (80),A · LDH (81),A · JP FF80: from there on the code is inside, and DMA holds the bus
        GameBoyRig rig = new GameBoyRig(Map.of(GameBoyCoreTypes.INTERNAL_HIGH_RAM, GameBoyCoreTypes.YES),
                "3E 3C E0 80 E0 81 C3 80 FF", true);
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, LIMIT);
        List<Moment> moments = new ArrayList<>();
        moments.add(momentOf(rig));
        for (int edge = 0; edge < 28; edge++) {
            rig.engine().advance(1); // the next input is never at the time of a moment
            if (edge == 16 || edge == 22) {
                rig.set("dma", edge == 16 ? Value.ONE : Value.ZERO);
                moments.add(momentOf(rig));
                rig.engine().advance(1);
            }
            rig.edge();
            moments.add(momentOf(rig));
        }

        assertThat(moments.stream().map(moment -> moment.core().state().highRam()).distinct().count()).isGreaterThan(1);
        for (int index = moments.size() - 1; index >= 0; index--) {
            Moment expected = moments.get(index);
            assertThat(rig.engine().goToTime(expected.time())).isPresent();
            assertThat(momentOf(rig)).as("cycle %d", index).isEqualTo(expected);
        }
    }
}
