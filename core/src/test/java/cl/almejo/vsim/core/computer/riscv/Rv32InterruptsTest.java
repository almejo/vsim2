package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.C_NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.WFI;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.pair;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.DATA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The three interrupts: when they are taken, in which order, and WFI. */
class Rv32InterruptsTest {

    private static final int HANDLER = 0x2000;
    private static final int MIE = 0x0008;
    private static final int EVERY_INTERRUPT = 0x888;
    private static final int EXTERNAL = 11;
    private static final int TIMER = 7;
    private static final int SOFTWARE = 3;
    private static final Rv32Inputs TIMER_REQUEST = new Rv32Inputs(false, true, false);

    /** Every interrupt enabled and allowed. */
    private static Rv32Bench bench(int... program) {
        return new Rv32Bench().program(program).csr(Rv32Csr.MTVEC, HANDLER).csr(Rv32Csr.MIE, EVERY_INTERRUPT)
                .csr(Rv32Csr.MSTATUS, MIE).register(A0, DATA);
    }

    private static void assertTaken(Rv32Bench bench, int code, int address) {
        bench.assertTrapped(HANDLER, Rv32Cause.INTERRUPT | code, address, 0);
        assertThat(bench.state().instruction()).isEqualTo(new Rv32State.Instruction(address,
                Rv32Cause.INTERRUPT | code, Rv32State.Instruction.Form.INTERRUPT));
        assertThat(bench.state().progress().beganAtLastEdge()).isTrue();
        assertThat(bench.state().machine().interruptsAllowed()).isFalse();
    }

    @Test
    void everyMixOfRequestsTakesTheFirstInItsOrderInOneClock() {
        for (int mix = 1; mix < 8; mix++) {
            Rv32Bench bench = bench(Rv32Assembler.addi(A1, ZERO, 1));
            bench.inputs = new Rv32Inputs((mix & 4) != 0, (mix & 1) != 0, (mix & 2) != 0);
            assertThat(bench.instruction()).isOne();
            assertTaken(bench, mix >= 4 ? EXTERNAL : mix >= 2 ? SOFTWARE : TIMER, START);
            assertThat(bench.register(A1)).isZero();
        }
    }

    @Test
    void theOrderIsOnlyAmongTheEnabledOnes() {
        Rv32Bench bench = bench(NOP).csr(Rv32Csr.MIE, 1 << TIMER);
        bench.inputs = new Rv32Inputs(true, true, true);
        bench.step();
        assertTaken(bench, TIMER, START);
    }

    @Test
    void withVectorsEachInterruptHasItsOwnPlace() {
        assertVector(new Rv32Inputs(true, false, false), EXTERNAL);
        assertVector(new Rv32Inputs(false, true, false), TIMER);
        assertVector(new Rv32Inputs(false, false, true), SOFTWARE);
    }

    private static void assertVector(Rv32Inputs inputs, int code) {
        Rv32Bench bench = bench(NOP).csr(Rv32Csr.MTVEC, HANDLER | 1);
        bench.inputs = inputs;
        bench.step().assertTrapped(HANDLER + 4 * code, Rv32Cause.INTERRUPT | code, START, 0);
    }

    @Test
    void theMachineMayForbidThemButAUserProgramMayNot() {
        Rv32Bench machine = bench(NOP).csr(Rv32Csr.MSTATUS, 0);
        machine.inputs = TIMER_REQUEST;
        machine.step();
        assertThat(machine.pc()).isEqualTo(START + 4);
        Rv32Bench user = bench(NOP).csr(Rv32Csr.MSTATUS, 0).mode(Rv32MachineState.Mode.USER);
        user.inputs = TIMER_REQUEST;
        user.step();
        assertTaken(user, TIMER, START);
    }

    @Test
    void anInstructionThatAllowsThemIsFollowedByTheInterrupt() {
        Rv32Bench bench = bench(Rv32Assembler.csr(6, ZERO, Rv32Csr.MSTATUS, MIE), NOP).csr(Rv32Csr.MSTATUS, 0);
        bench.inputs = TIMER_REQUEST;
        bench.step();
        assertThat(bench.pc()).isEqualTo(START + 4);
        bench.step();
        assertTaken(bench, TIMER, START + 4);
    }

    @Test
    void aLoadAStoreAndAnAtomicEndBeforeTheInterrupt() {
        int[] program = {Rv32Assembler.lw(A1, 0, A0), Rv32Assembler.sw(A0, 4, A0),
            Rv32Assembler.amoadd(A1, A0, A0)};
        int[] edges = {2, 2, 3};
        for (int index = 0; index < program.length; index++) {
            Rv32Bench bench = bench(program[index]).step();
            bench.inputs = TIMER_REQUEST;
            bench.steps(edges[index] - 1);
            assertThat(bench.pc()).isEqualTo(START + 4);
            bench.step();
            assertTaken(bench, TIMER, START + 4);
        }
    }

    @Test
    void anInterruptInTheMiddleOfAFetchDropsTheHalf() {
        int crossing = Rv32Assembler.addi(A1, ZERO, 5);
        Rv32Bench bench = bench(Rv32Assembler.jal(ZERO, 6), pair(0, crossing), crossing >>> 16);
        bench.steps(2);
        assertThat(bench.state().progress().keptHalf()).isNotEqualTo(Rv32State.NO_HALF);
        bench.inputs = TIMER_REQUEST;
        bench.step();
        assertTaken(bench, TIMER, START + 6);
        assertThat(bench.state().progress().keptHalf()).isEqualTo(Rv32State.NO_HALF);
    }

    @Test
    void anInterruptGoesBeforeAnExceptionAtTheSameEdge() {
        Rv32Bench illegal = bench(pair(C_NOP, 0)).step();
        illegal.inputs = TIMER_REQUEST;
        illegal.step();
        assertTaken(illegal, TIMER, START + 2);
        Rv32Bench unanswered = bench(NOP);
        unanswered.bus.leaveUndefined(START, 1);
        unanswered.inputs = TIMER_REQUEST;
        unanswered.step();
        assertTaken(unanswered, TIMER, START);
    }

    @Test
    void afterTheHandlerTheProgramGoesOnWhereItWas() {
        Rv32Bench bench = bench(Rv32Assembler.addi(A1, A1, 1), Rv32Assembler.addi(A1, A1, 2));
        bench.bus.load(HANDLER, Rv32Assembler.MRET);
        bench.step();
        bench.inputs = TIMER_REQUEST;
        bench.step();
        bench.inputs = Rv32Inputs.NONE;
        bench.steps(2);
        assertThat(bench.register(A1)).isEqualTo(3);
        assertThat(bench.state().machine().interruptsAllowed()).isTrue();
    }

    @Test
    void anInterruptWithoutAHandlerStops() {
        Rv32Bench bench = new Rv32Bench().program(NOP).csr(Rv32Csr.MIE, EVERY_INTERRUPT).csr(Rv32Csr.MSTATUS, MIE);
        bench.inputs = TIMER_REQUEST;
        bench.step().assertTrap(Rv32Cause.INTERRUPT | TIMER, START, 0);
    }

    @Test
    void waitingShowsNothingOnTheBusAndCountsTheClocks() {
        Rv32Bench bench = bench(WFI);
        assertThat(bench.instruction()).isOne();
        int cycles = bench.readCsr(Rv32Csr.MCYCLE);
        long begun = bench.state().progress().begun();
        int accesses = bench.bus.accesses();
        bench.steps(5);
        assertThat(bench.core.isWaiting()).isTrue();
        assertThat(bench.state().access()).isEqualTo(new Rv32Access(START, 0, 0, Rv32Access.Kind.NONE));
        assertThat(bench.bus.accesses()).isEqualTo(accesses);
        assertThat(bench.readCsr(Rv32Csr.MCYCLE)).isEqualTo(cycles + 5);
        assertThat(bench.state().progress().begun()).isEqualTo(begun);
    }

    @Test
    void waitingEndsWithTheInterruptWhenTheyAreAllowed() {
        Rv32Bench bench = bench(WFI).steps(3);
        bench.inputs = TIMER_REQUEST;
        bench.step();
        assertTaken(bench, TIMER, START + 4);
        assertThat(bench.core.isWaiting()).isFalse();
    }

    @Test
    void waitingEndsWithoutTheInterruptWhenTheyAreNot() {
        Rv32Bench bench = bench(pair(C_NOP, WFI), pair(WFI >>> 16, Rv32Assembler.cLi(A1, 7)))
                .csr(Rv32Csr.MSTATUS, 0).steps(4);
        assertThat(bench.core.isWaiting()).isTrue();
        bench.inputs = TIMER_REQUEST;
        bench.step();
        assertThat(bench.core.isWaiting()).isFalse();
        assertThat(bench.state().progress().beganAtLastEdge()).isFalse();
        bench.step();
        assertThat(bench.register(A1)).isEqualTo(7);
        assertThat(bench.readCsr(Rv32Csr.MCAUSE)).isZero();
    }

    @Test
    void aRequestThatIsNotEnabledDoesNotEndTheWaitAndOneAlreadyThereSkipsIt() {
        Rv32Bench disabled = bench(WFI).csr(Rv32Csr.MIE, 1 << EXTERNAL).step();
        disabled.inputs = TIMER_REQUEST;
        assertThat(disabled.steps(4).core.isWaiting()).isTrue();
        Rv32Bench already = bench(WFI, NOP).csr(Rv32Csr.MSTATUS, 0);
        already.inputs = TIMER_REQUEST;
        already.step();
        assertThat(already.core.isWaiting()).isFalse();
        assertThat(already.pc()).isEqualTo(START + 4);
    }
}
