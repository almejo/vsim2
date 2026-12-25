package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A2;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.addi;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.jal;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lui;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.lw;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.sw;
import static org.assertj.core.api.Assertions.assertThat;

/** Editing the part while a program runs: what only changes its look does not stop the program. */
class RiscvCoreEditedWhileRunningTest {

    private static final Map<String, Object> COMPACT = Map.of(RiscvCoreTypes.SHOW_REGISTERS, false);
    private static final Map<String, Object> FULL = Map.of(RiscvCoreTypes.SHOW_REGISTERS, true);
    private static final int EDGES = 120;
    private static final int HALF_CLOCK = 50;

    /** Counts in the RAM for ever: fetches, stores and loads, so an edit meets each of them. */
    private static final int[] COUNTING = {
        lui(A0, 1), addi(A1, A1, 1), sw(A1, 0, A0), lw(A2, 0, A0), sw(A2, 4, A0), jal(ZERO, -16)};

    private static void assertSame(RiscvRig edited, RiscvRig alone, String when) {
        assertThat(edited.shown()).as(when).isEqualTo(alone.shown());
        for (String net : List.of("address", "dataOut", "read", "write", "halt")) {
            assertThat(edited.net(net)).as("%s, %s", net, when).isEqualTo(alone.net(net));
        }
    }

    /** {@code after} units after the edge: at it, with each of its outputs, and once they all arrived. */
    @ParameterizedTest
    @CsvSource({"0,clock", "1,clock", "2,clock", "3,clock", "20,clock", "0,level", "1,level", "2,level", "3,level"})
    void showingOrHidingTheRegistersDoesNotDisturbTheProgram(int after, String write) {
        RiscvRig.Setup setup = RiscvRig.Setup.of(COUNTING).ramParameters("level".equals(write)
                ? Map.of(MemoryTypes.WRITE, MemoryTypes.WRITE_LEVEL) : Map.of());
        RiscvRig edited = new RiscvRig(setup);
        RiscvRig alone = new RiscvRig(setup);

        for (int edge = 0; edge < EDGES; edge++) {
            for (RiscvRig rig : List.of(edited, alone)) {
                rig.engine().setInput("clk", Value.ONE);
                rig.engine().advance(after);
            }
            edited.change(edge % 2 == 0 ? COMPACT : FULL);
            assertSame(edited, alone, "at the edit of edge " + edge);
            for (int unit = 1; unit <= 4; unit++) {
                edited.engine().advance(1);
                alone.engine().advance(1);
                assertSame(edited, alone, unit + " after the edit of edge " + edge);
            }
            for (RiscvRig rig : List.of(edited, alone)) {
                rig.engine().advance(HALF_CLOCK);
                rig.set("clk", Value.ZERO);
            }
        }

        assertThat(edited.register(A1)).isGreaterThan(5);
        assertThat(edited.writtenRam()).isEqualTo(alone.writtenRam());
        assertThat(edited.problems()).isEmpty();
    }

    @Test
    void anotherStartAddressIsAnotherProcessorAndStartsAgain() {
        RiscvRig rig = new RiscvRig(RiscvRig.Setup.of(COUNTING));
        rig.edges(20);
        assertThat(rig.register(A1)).isPositive();

        rig.change(Map.of(RiscvCoreTypes.START_ADDRESS, "0x00000008"));

        assertThat(rig.register(A1)).isZero();
        assertThat(rig.shown().state().pc()).isEqualTo(8);
    }
}
