package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A2;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A3;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.C_NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.pair;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.DATA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Resets, and saving and restoring the whole state at any clock. */
class Rv32StateTest {

    private static final int EDGES = 400;

    /** A loop with every stage in it: loads, stores, atomics, short instructions and one across two words. */
    private static Rv32Bench loop() {
        int crossing = Rv32Assembler.lhu(A2, 2, A0);
        return new Rv32Bench().program(
                Rv32Assembler.lui(A0, DATA >>> 12),
                Rv32Assembler.amoadd(A1, A3, A0),
                Rv32Assembler.lr(A2, A0),
                Rv32Assembler.sc(A3, A2, A0),
                pair(Rv32Assembler.cAddi(A3, 3), crossing),
                pair(crossing >>> 16, Rv32Assembler.cSw(A2, 4, A0)),
                Rv32Assembler.sb(A1, 9, A0),
                pair(C_NOP, Rv32Assembler.cAddi(A3, 1)),
                Rv32Assembler.jal(ZERO, -28));
    }

    @Test
    void aResetGoesBackToTheStart() {
        Rv32Bench bench = loop();
        Rv32State fresh = bench.state();
        assertThat(fresh.pc()).isEqualTo(START);
        assertThat(fresh.stage()).isEqualTo(Rv32State.Stage.FETCH);
        assertThat(fresh.registers()).isEqualTo(new Rv32Registers(new int[Rv32Registers.COUNT]));
        assertThat(fresh.problem()).isEqualTo(Optional.empty());
        for (int edges = 1; edges < 30; edges++) {
            bench.steps(edges);
            bench.core.reset();
            assertThat(bench.state()).isEqualTo(fresh);
        }
    }

    @Test
    void theStartAddressIsAnyEvenOne() {
        Rv32Core core = new Rv32Core(new Rv32Options(0x80000002, Rv32Options.UnansweredRead.STOP));
        assertThat(core.state().pc()).isEqualTo(0x80000002);
        assertThat(core.state().access().address()).isEqualTo(0x80000000);
        assertThatThrownBy(() -> new Rv32Options(1, Rv32Options.UnansweredRead.STOP))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aStoppedCoreTouchesNothingUntilAReset() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.addi(A0, ZERO, 5), 0);
        bench.steps(2);
        int accesses = bench.bus.accesses();
        Rv32State stopped = bench.state();
        bench.steps(5);
        assertThat(bench.bus.accesses()).isEqualTo(accesses);
        assertThat(bench.state().registers()).isEqualTo(stopped.registers());
        assertThat(bench.state().problem()).isEqualTo(stopped.problem());
        assertThat(bench.state().progress().beganAtLastEdge()).isFalse();
        assertThat(bench.state().progress().begun()).isEqualTo(stopped.progress().begun());
        bench.core.reset();
        assertThat(bench.state().problem()).isEmpty();
    }

    @Test
    void savingAndRestoringAtEveryClockIsTheStraightRun() {
        Rv32Bench straight = loop();
        Rv32Bench restored = loop();
        Set<Rv32State.Stage> stages = EnumSet.noneOf(Rv32State.Stage.class);
        for (int edge = 0; edge < EDGES; edge++) {
            straight.step();
            Rv32Core other = new Rv32Core(Rv32Options.defaults());
            other.restore(restored.state());
            other.step(restored.bus, Rv32Inputs.NONE);
            restored.core.restore(other.state());
            assertThat(restored.state()).as("edge %d", edge).isEqualTo(straight.state());
            stages.add(straight.state().stage());
        }
        assertThat(restored.bus.contents()).isEqualTo(straight.bus.contents());
        assertThat(stages).isEqualTo(EnumSet.complementOf(EnumSet.of(Rv32State.Stage.WAITING,
                Rv32State.Stage.STOPPED)));
        assertThat(straight.register(A3)).isPositive();
    }
}
