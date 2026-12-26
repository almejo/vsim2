package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A2;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.C_NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.pair;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.DATA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The exceptions with a handler, going back from it, and user mode. */
class Rv32TrapsTest {

    private static final int HANDLER = 0x2000;
    private static final int MIE = 0x0008;
    private static final int MPIE = 0x0080;
    private static final int MPP_MACHINE = 0x1800;
    private static final int MPRV = 0x20000;
    private static final int TIMEOUT_WAIT = 0x200000;

    private static Rv32Bench bench(int... program) {
        return new Rv32Bench(Rv32Options.UnansweredRead.ACCESS_FAULT).program(program).csr(Rv32Csr.MTVEC, HANDLER)
                .register(A0, DATA).register(A1, 0x55);
    }

    private static void assertException(int word, int cause, int value) {
        Rv32Bench bench = bench(word);
        bench.bus.leaveUndefined(DATA, 0b1111);
        bench.instruction();
        bench.assertTrapped(HANDLER, cause, START, value);
        assertThat(bench.register(A2)).isZero();
        assertThat(bench.bus.at(DATA)).isZero();
    }

    @Test
    void everyExceptionLeavesItsCauseItsAddressAndItsValue() {
        assertException(0xFFFFFFFF, Rv32Cause.ILLEGAL_INSTRUCTION, 0xFFFFFFFF);
        assertException(Rv32Assembler.csrRead(A2, Rv32Csr.TIME), Rv32Cause.ILLEGAL_INSTRUCTION, 0xC0102673);
        assertException(Rv32Assembler.EBREAK, Rv32Cause.BREAKPOINT, 0);
        assertException(Rv32Assembler.ECALL, Rv32Cause.CALL_FROM_MACHINE, 0);
        assertException(Rv32Assembler.lw(A2, 6, A0), Rv32Cause.MISALIGNED_LOAD, DATA + 6);
        assertException(Rv32Assembler.lb(A2, 3, A0), Rv32Cause.LOAD_ACCESS_FAULT, DATA + 3);
        assertException(Rv32Assembler.lr(A2, A0), Rv32Cause.LOAD_ACCESS_FAULT, DATA);
        assertException(Rv32Assembler.sh(A1, 1, A0), Rv32Cause.MISALIGNED_STORE, DATA + 1);
        assertException(Rv32Assembler.amoadd(A2, A1, A0), Rv32Cause.STORE_ACCESS_FAULT, DATA);
    }

    @Test
    void anUnansweredFetchTrapsWithTheHalfThatFailed() {
        Rv32Bench whole = bench(NOP);
        whole.bus.leaveUndefined(START, 1);
        whole.step().assertTrapped(HANDLER, Rv32Cause.FETCH_ACCESS_FAULT, START, START);
        Rv32Bench second = bench(pair(C_NOP, NOP));
        second.bus.leaveUndefined(START + 4, 1);
        second.steps(2).assertTrapped(HANDLER, Rv32Cause.FETCH_ACCESS_FAULT, START + 2, START + 4);
        assertThat(second.state().progress().keptHalf()).isEqualTo(Rv32State.NO_HALF);
    }

    @Test
    void aShortInstructionTrapsWithItsOwnAddressAndBits() {
        Rv32Bench illegal = bench(pair(C_NOP, 0x9C01)).steps(2);
        illegal.assertTrapped(HANDLER, Rv32Cause.ILLEGAL_INSTRUCTION, START + 2, 0x9C01);
        Rv32Bench load = bench(pair(C_NOP, Rv32Assembler.cLw(A1, 4, A0))).register(A0, DATA + 1).steps(2);
        load.assertTrapped(HANDLER, Rv32Cause.MISALIGNED_LOAD, START + 2, DATA + 5);
    }

    @Test
    void exceptionsIgnoreTheVectors() {
        Rv32Bench bench = bench(Rv32Assembler.ECALL).csr(Rv32Csr.MTVEC, HANDLER | 1);
        bench.instruction();
        bench.assertTrapped(HANDLER, Rv32Cause.CALL_FROM_MACHINE, START, 0);
    }

    @Test
    void theHandlerMayBeAtZeroOnceWritten() {
        Rv32Bench bench = bench(Rv32Assembler.ECALL).csr(Rv32Csr.MTVEC, 0);
        bench.instruction();
        bench.assertTrapped(0, Rv32Cause.CALL_FROM_MACHINE, START, 0);
    }

    @Test
    void anUnansweredReadStillStopsWithThatOption() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.lw(A2, 0, A0)).csr(Rv32Csr.MTVEC, HANDLER)
                .register(A0, DATA);
        bench.bus.leaveUndefined(DATA, 1);
        bench.instruction();
        bench.assertUnansweredRead(Rv32Cause.LOAD_ACCESS_FAULT, START, DATA);
    }

    @Test
    void aTrapStacksTheModeAndTheInterrupts() {
        for (int enabled : new int[] {0, MIE}) {
            for (Rv32MachineState.Mode mode : Rv32MachineState.Mode.values()) {
                Rv32Bench bench = bench(Rv32Assembler.ECALL).csr(Rv32Csr.MSTATUS, enabled | MPRV).mode(mode);
                bench.instruction();
                boolean machine = mode == Rv32MachineState.Mode.MACHINE;
                bench.assertTrapped(HANDLER, machine ? Rv32Cause.CALL_FROM_MACHINE : Rv32Cause.CALL_FROM_USER,
                        START, 0);
                assertThat(bench.readCsr(Rv32Csr.MSTATUS)).isEqualTo((enabled == 0 ? 0 : MPIE) | MPRV
                        | (machine ? MPP_MACHINE : 0));
            }
        }
    }

    @Test
    void goingBackRestoresTheModeAndTheInterrupts() {
        Rv32Bench machine = bench(Rv32Assembler.MRET).csr(Rv32Csr.MEPC, 0x3002)
                .csr(Rv32Csr.MSTATUS, MPP_MACHINE | MPRV);
        assertThat(machine.instruction()).isOne();
        assertThat(machine.pc()).isEqualTo(0x3002);
        assertThat(machine.state().machine().mode()).isEqualTo(Rv32MachineState.Mode.MACHINE);
        assertThat(machine.readCsr(Rv32Csr.MSTATUS)).isEqualTo(MPIE | MPRV);
        Rv32Bench user = bench(Rv32Assembler.MRET).csr(Rv32Csr.MSTATUS, MPIE | MPRV);
        user.instruction();
        assertThat(user.state().machine().mode()).isEqualTo(Rv32MachineState.Mode.USER);
        assertThat(user.readCsr(Rv32Csr.MSTATUS)).isEqualTo(MIE | MPIE);
    }

    @Test
    void aUserProgramMayNotGoBackNorWaitWhenTheMachineSaysSo() {
        Rv32Bench back = bench(Rv32Assembler.MRET).mode(Rv32MachineState.Mode.USER);
        back.instruction();
        back.assertTrapped(HANDLER, Rv32Cause.ILLEGAL_INSTRUCTION, START, Rv32Assembler.MRET);
        Rv32Bench forbidden = bench(Rv32Assembler.WFI).csr(Rv32Csr.MSTATUS, TIMEOUT_WAIT)
                .mode(Rv32MachineState.Mode.USER);
        forbidden.instruction();
        forbidden.assertTrapped(HANDLER, Rv32Cause.ILLEGAL_INSTRUCTION, START, Rv32Assembler.WFI);
        Rv32Bench allowed = bench(Rv32Assembler.WFI).mode(Rv32MachineState.Mode.USER);
        allowed.instruction();
        assertThat(allowed.state().stage()).isEqualTo(Rv32State.Stage.WAITING);
        Rv32Bench machine = bench(Rv32Assembler.WFI).csr(Rv32Csr.MSTATUS, TIMEOUT_WAIT);
        machine.instruction();
        assertThat(machine.state().stage()).isEqualTo(Rv32State.Stage.WAITING);
    }

    @Test
    void theReturnsOfOtherModesDoNotExist() {
        for (int word : new int[] {0x10200073, 0x00200073, 0x12000073, 0x30200173}) {
            assertException(word, Rv32Cause.ILLEGAL_INSTRUCTION, word);
        }
    }

    @Test
    void aTrapLeavesTheReservation() {
        Rv32Bench bench = bench(Rv32Assembler.lr(A2, A0), Rv32Assembler.ECALL);
        bench.bus.load(HANDLER, Rv32Assembler.sc(A2, A1, A0));
        bench.instructions(3);
        assertThat(bench.register(A2)).isZero();
        assertThat(bench.bus.at(DATA)).isEqualTo(0x55);
    }
}
