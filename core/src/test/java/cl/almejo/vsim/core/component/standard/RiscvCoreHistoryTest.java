package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A2;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A3;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ECALL;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.WFI;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.addi;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.amoadd;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.csrWrite;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.jal;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lb;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lui;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.sb;
import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás» with the CPU: going back to any clock, in any stage, shows what that clock showed. */
class RiscvCoreHistoryTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final int MIE_CSR = 0x304;

    /** Every stage: fetch, load, store, the two clocks of an AMO, waiting and a stop without a handler. */
    private static final int[] PROGRAM = {
        lui(A0, 1), addi(A1, ZERO, 0x5A), sb(A1, 1, A0), lb(A2, 1, A0), amoadd(A3, A1, A0),
        addi(A1, ZERO, 0x80), csrWrite(MIE_CSR, A1), WFI, NOP, ECALL, jal(ZERO, 0)};

    private record Moment(long time, VisibleState.RiscvCoreState core, List<Long> pins) {
    }

    private static Moment momentOf(RiscvRig rig) {
        return new Moment(rig.engine().now(), rig.shown(), List.of(rig.net("address").bits(),
                rig.net("read").bits(), rig.net("write").bits(), rig.net("dataOut").bits(), rig.net("halt").bits()));
    }

    private static List<Moment> run(RiscvRig rig, int edges) {
        List<Moment> moments = new ArrayList<>();
        moments.add(momentOf(rig));
        for (int edge = 0; edge < edges; edge++) {
            rig.engine().advance(1); // the next input is never at the time of a moment
            if (edge == 16) {
                rig.set("TMR", Value.ONE);
            }
            rig.edge();
            moments.add(momentOf(rig));
        }
        return moments;
    }

    private static RiscvRig withHistory() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(PROGRAM));
        rig.engine().setEventsPerPhoto(8);
        rig.engine().setHistoryEnabled(true, LIMIT);
        return rig;
    }

    @Test
    void goingBackToEachClockShowsWhatItShowedAndGoingOnAgainMatchesAStraightRun() {
        RiscvRig rig = withHistory();
        List<Moment> moments = run(rig, 24);
        List<Moment> straight = run(new RiscvRig(RiscvRig.Setup.of(PROGRAM)), 24);
        assertThat(moments).extracting(Moment::core).containsExactlyElementsOf(straight.stream()
                .map(Moment::core).toList());
        assertThat(moments.getLast().core().state().stage().name()).isEqualTo("STOPPED");

        for (int index = moments.size() - 1; index >= 0; index--) {
            Moment expected = moments.get(index);
            assertThat(rig.engine().goToTime(expected.time())).isPresent();
            assertThat(momentOf(rig)).as("clock %d", index).isEqualTo(expected);
        }
        assertThat(rig.engine().goToTime(moments.getLast().time())).isPresent();
        assertThat(momentOf(rig)).isEqualTo(moments.getLast());
    }
}
