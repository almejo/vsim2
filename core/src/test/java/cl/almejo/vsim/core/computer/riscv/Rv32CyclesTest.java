package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.C_NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.pair;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.DATA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** How many clocks each kind of instruction takes, what is on the bus in each one, and the half words kept. */
class Rv32CyclesTest {

    private static Rv32Access fetch(int address) {
        return new Rv32Access(address, 0, Rv32Access.WHOLE_WORD, Rv32Access.Kind.READ);
    }

    private static Rv32Access nothing(int address) {
        return new Rv32Access(address, 0, 0, Rv32Access.Kind.NONE);
    }

    @Test
    void theFirstFetchIsShownFromTheReset() {
        assertThat(new Rv32Bench().state().access()).isEqualTo(fetch(START));
    }

    @Test
    void mostInstructionsTakeOneClockJumpsToo() {
        Rv32Bench bench = new Rv32Bench().program(NOP, Rv32Assembler.jal(ZERO, 8), 0,
                Rv32Assembler.beq(ZERO, ZERO, 12), 0, 0, Rv32Assembler.operation(1, 4, A0, A0, A1));
        assertThat(bench.instructions(4)).containsOnly(1);
        assertThat(bench.pc()).isEqualTo(START + 28);
    }

    @Test
    void theNextFetchIsShownAtTheEdgeThatRunsAnInstruction() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.jal(ZERO, 0x100)).step();
        assertThat(bench.state().access()).isEqualTo(fetch(START + 0x100));
    }

    @Test
    void theMemoryTakesItsClocks() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.lw(A1, 0, A0), Rv32Assembler.sw(A1, 4, A0),
                Rv32Assembler.lr(A1, A0), Rv32Assembler.sc(A1, A1, A0), Rv32Assembler.sc(A1, A1, A0),
                Rv32Assembler.amoadd(A1, A1, A0), NOP).register(A0, DATA);
        assertThat(bench.instructions(7)).isEqualTo(List.of(2, 2, 2, 2, 2, 3, 1));
    }

    @Test
    void anAtomicReadsAndThenWrites() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.amoadd(A1, A1, A0)).register(A0, DATA)
                .register(A1, 5);
        bench.bus.load(DATA, 10);
        assertThat(bench.step().state().access())
                .isEqualTo(new Rv32Access(DATA, 0, Rv32Access.WHOLE_WORD, Rv32Access.Kind.READ));
        assertThat(bench.state().stage()).isEqualTo(Rv32State.Stage.MODIFY);
        assertThat(bench.step().state().access())
                .isEqualTo(new Rv32Access(DATA, 15, Rv32Access.WHOLE_WORD, Rv32Access.Kind.WRITE));
        assertThat(bench.step().state().access()).isEqualTo(fetch(START + 4));
    }

    @Test
    void twoShortInstructionsUseTheBusOnce() {
        Rv32Bench bench = new Rv32Bench().halves(C_NOP, C_NOP, C_NOP, C_NOP).step();
        assertThat(bench.state().access()).isEqualTo(nothing(START));
        assertThat(bench.state().progress().keptHalf()).isEqualTo(C_NOP);
        assertThat(bench.step().state().access()).isEqualTo(fetch(START + 4));
        assertThat(bench.bus.accesses()).isOne();
    }

    @Test
    void longInstructionsAcrossWordsTakeOneClockInARow() {
        int[] words = {pair(C_NOP, NOP), pair(NOP >>> 16, NOP), pair(NOP >>> 16, C_NOP), NOP};
        Rv32Bench bench = new Rv32Bench().program(words);
        assertThat(bench.instructions(5)).containsOnly(1);
        assertThat(bench.pc()).isEqualTo(START + 16);
        assertThat(bench.bus.accesses()).isEqualTo(4);
    }

    @Test
    void aJumpIntoALongInstructionAcrossWordsCostsOneMore() {
        int crossing = Rv32Assembler.addi(A1, ZERO, 0x123);
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.jal(ZERO, 6), pair(0, crossing),
                pair(crossing >>> 16, C_NOP));
        assertThat(bench.instruction()).isOne();
        bench.step();
        assertThat(bench.state().progress().beganAtLastEdge()).isFalse();
        assertThat(bench.state().access()).isEqualTo(fetch(START + 8));
        bench.step();
        assertThat(bench.state().progress().beganAtLastEdge()).isTrue();
        assertThat(bench.register(A1)).isEqualTo(0x123);
        assertThat(bench.pc()).isEqualTo(START + 10);
    }

    @Test
    void aJumpToAShortInstructionInTheUpperHalfTakesNothingMore() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.jal(ZERO, 6),
                pair(0, Rv32Assembler.cLi(A1, 7)));
        assertThat(bench.instructions(2)).containsOnly(1);
        assertThat(bench.register(A1)).isEqualTo(7);
        assertThat(bench.state().access()).isEqualTo(fetch(START + 8));
    }

    @Test
    void theKeptHalfOutlivesALoadAndAStore() {
        Rv32Bench bench = new Rv32Bench().halves(Rv32Assembler.cLw(A1, 0, A0), Rv32Assembler.cSw(A1, 4, A0),
                Rv32Assembler.cSw(A1, 8, A0), Rv32Assembler.cLi(A1, 1)).register(A0, DATA);
        bench.bus.load(DATA, 42);
        assertThat(bench.instructions(4)).isEqualTo(List.of(2, 2, 2, 1));
        assertThat(bench.bus.accesses()).isEqualTo(5);
        assertThat(bench.bus.at(DATA + 8)).isEqualTo(42);
    }

    @Test
    void fenceIDropsTheKeptHalf() {
        int fence = Rv32Assembler.FENCE_I;
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.sw(A1, 8, A0),
                pair(C_NOP, fence), pair(fence >>> 16, Rv32Assembler.cLi(A1, 1)), NOP).register(A0, START);
        bench.instructions(2);
        bench.instruction();
        assertThat(bench.state().progress().keptHalf()).isEqualTo(Rv32State.NO_HALF);
        assertThat(bench.state().access()).isEqualTo(fetch(START + 8));
    }

    @Test
    void theInstructionsThatBeginAreCounted() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.lw(A1, 0, A0), NOP).register(A0, DATA).step();
        assertThat(bench.state().progress()).extracting(Rv32State.Progress::begun,
                Rv32State.Progress::beganAtLastEdge).containsExactly(1L, true);
        bench.step();
        assertThat(bench.state().progress()).extracting(Rv32State.Progress::begun,
                Rv32State.Progress::beganAtLastEdge).containsExactly(1L, false);
        assertThat(bench.state().progress().changedRegister()).isEqualTo(A1);
        bench.step();
        assertThat(bench.state().progress().begun()).isEqualTo(2);
        assertThat(bench.state().instruction()).isEqualTo(new Rv32State.Instruction(START + 4, NOP,
                Rv32State.Instruction.Form.FULL));
    }
}
