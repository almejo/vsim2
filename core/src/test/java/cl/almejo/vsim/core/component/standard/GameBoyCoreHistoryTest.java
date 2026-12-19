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
    void aResetOfTheRigStartsFromNothing() {
        GameBoyRig rig = new GameBoyRig(Map.of(), PROGRAM, true);
        rig.edges(5);
        rig.set("rst", Value.ONE);
        rig.edge();

        assertThat(rig.shown().state().cycleInInstruction()).isZero();
    }
}
