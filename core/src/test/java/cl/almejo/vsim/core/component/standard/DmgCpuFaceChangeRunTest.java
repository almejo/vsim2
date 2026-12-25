package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Changing «Cara» while a program runs, at any instant of a cycle, against a chip that is left alone. */
class DmgCpuFaceChangeRunTest {

    private static final List<String> FORMS = List.of(DmgCpuTypes.FORM_FULL, DmgCpuTypes.FORM_COMPACT,
            DmgCpuTypes.FORM_TABS);
    private static final int CYCLES_PER_CHANGE = 3;
    private static final int HALF_CYCLE = 50;

    /** The instant of the cycle the face changes at. */
    private enum Moment { BEFORE_THE_EDGE, AT_THE_EDGE, WITH_ITS_OUTPUTS, HALF_A_CYCLE_LATER }

    private static GameBoyConsoleRig chip(byte[] program) {
        return GameBoyConsoleRig.chip(program, GameBoyCoreTypes.READ_FF);
    }

    private static void changeWhen(boolean now, GameBoyConsoleRig rig, String form) {
        if (now) {
            rig.changeFace(form);
        }
    }

    private static void edgeChangingFace(GameBoyConsoleRig rig, Moment moment, String form) {
        changeWhen(moment == Moment.BEFORE_THE_EDGE, rig, form);
        rig.engine().setInput(GameBoyConsoleRig.CLOCK, Value.ONE);
        changeWhen(moment == Moment.AT_THE_EDGE, rig, form);
        rig.engine().advance(1);
        changeWhen(moment == Moment.WITH_ITS_OUTPUTS, rig, form);
        rig.engine().advance(HALF_CYCLE - 1);
        changeWhen(moment == Moment.HALF_A_CYCLE_LATER, rig, form);
        rig.set(GameBoyConsoleRig.CLOCK, Value.ZERO);
    }

    private static void assertSame(GameBoyConsoleRig changed, GameBoyConsoleRig alone, int cycle) {
        assertThat(changed.engine().snapshot().componentState(GameBoyConsoleRig.CHIP)).as("cycle %d", cycle)
                .isEqualTo(alone.engine().snapshot().componentState(GameBoyConsoleRig.CHIP));
        for (String net : List.of("A", "DO", "RD", "WR", "CS", "D", "WE", "INI")) {
            assertThat(changed.net(net)).as("%s, cycle %d", net, cycle).isEqualTo(alone.net(net));
        }
    }

    private static void assertGoesOn(byte[] program, int warmUp, Moment moment) {
        GameBoyConsoleRig alone = chip(program);
        GameBoyConsoleRig changed = chip(program);
        alone.edges(warmUp);
        changed.edges(warmUp);
        for (int cycle = 0; cycle < 900; cycle++) {
            alone.edge();
            if (cycle % CYCLES_PER_CHANGE == 0) {
                edgeChangingFace(changed, moment, FORMS.get(cycle / CYCLES_PER_CHANGE % FORMS.size()));
            } else {
                changed.edge();
            }
            assertSame(changed, alone, cycle);
        }
        assertThat(changed.ram()).isEqualTo(alone.ram());
    }

    @ParameterizedTest
    @EnumSource(Moment.class)
    void theProgramGoesOnAsIfTheFaceHadNotChanged(Moment moment) {
        assertGoesOn(DmgCpuPrograms.timer("05"), 200, moment);
    }

    @ParameterizedTest
    @EnumSource(Moment.class)
    void aDmaGoesOnToo(Moment moment) {
        assertGoesOn(DmgCpuPrograms.directMemoryAccess("C1", "2C"), 2_500, moment);
    }

    @Test
    void twoChangesAtTheSameEdgeAreAsOne() {
        GameBoyConsoleRig alone = chip(DmgCpuPrograms.timer("05"));
        GameBoyConsoleRig changed = chip(DmgCpuPrograms.timer("05"));
        alone.edges(200);
        changed.edges(200);
        for (int cycle = 0; cycle < 300; cycle++) {
            alone.edge();
            changed.engine().setInput(GameBoyConsoleRig.CLOCK, Value.ONE);
            changed.changeFace(DmgCpuTypes.FORM_FULL);
            changed.changeFace(DmgCpuTypes.FORM_COMPACT);
            changed.engine().advance(HALF_CYCLE);
            changed.set(GameBoyConsoleRig.CLOCK, Value.ZERO);
            assertSame(changed, alone, cycle);
        }
    }
}
