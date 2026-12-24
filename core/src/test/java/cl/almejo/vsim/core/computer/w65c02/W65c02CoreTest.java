package cl.almejo.vsim.core.computer.w65c02;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class W65c02CoreTest {

    @Test
    void theResetTakesSevenCyclesReadsItsVectorAndWritesNothing() {
        W65c02Bench bench = new W65c02Bench();
        bench.put(0xFFFC, 0x34, 0x12);

        assertThat(bench.addresses(7)).containsExactly(0, 0, 0x0100, 0x01FF, 0x01FE, 0xFFFC, 0xFFFD);

        assertThat(bench.registers()).isEqualTo(
                new W65c02State.Registers(0, 0, 0, 0xFD, 0x1234, W65c02Flags.INTERRUPTS_DISABLED));
        assertThat(bench.core.lastAccess().signal()).isEqualTo(W65c02Access.Signal.VECTOR_PULL);
        assertThat(bench.memory[0x01FF]).isZero();
    }

    @Test
    void anIndexCostsACycleOnlyAcrossAPageButAlwaysInAStore() {
        W65c02Bench bench = W65c02Bench.running(0xA2, 0x01, 0xBD, 0x00, 0x10, 0xBD, 0xFF, 0x10, 0x9D, 0x00, 0x10);
        bench.instruction();

        assertThat(bench.instruction()).isEqualTo(4);
        assertThat(bench.instruction()).isEqualTo(5);
        assertThat(bench.core.lastAccess().address()).isEqualTo(0x1100);
        assertThat(bench.instruction()).isEqualTo(5);
    }

    @Test
    void theCyclesShownGrowWhenABranchIsTaken() {
        W65c02Bench bench = W65c02Bench.running(0x80, 0x02);
        bench.cycles(1);
        assertThat(bench.core.state().sequence().cycles()).isEqualTo(3);
        W65c02Bench far = W65c02Bench.running(0x80, 0x80);
        far.cycles(2);
        assertThat(far.core.state().sequence().cycles()).isEqualTo(4);
        assertThat(far.addresses(2)).containsExactly(0x0202, 0x0282);
        assertThat(far.registers().pc()).isEqualTo(0x0182);
    }

    @Test
    void theIndirectJumpAcrossAPageReadsTheRightByteInItsLastCycle() {
        W65c02Bench bench = W65c02Bench.running(0x6C, 0xFF, 0x10);
        bench.put(0x10FF, 0x34);
        bench.put(0x1000, 0x99);
        bench.put(0x1100, 0x12);

        assertThat(bench.addresses(6)).containsExactly(0x0200, 0x0201, 0x0202, 0x10FF, 0x1000, 0x1100);
        assertThat(bench.registers().pc()).isEqualTo(0x1234);
    }

    @Test
    void anInstructionThatChangesMemoryReadsTwiceWritesOnceAndLocksTheBus() {
        W65c02Bench bench = W65c02Bench.running(0xE6, 0x10);
        bench.memory[0x10] = 0x7F;
        bench.cycles(2);
        for (int index = 0; index < 3; index++) {
            assertThat(bench.memory[0x10]).isEqualTo(0x7F);
            bench.cycles(1);
            assertThat(bench.core.lastAccess().address()).isEqualTo(0x10);
            assertThat(bench.core.lastAccess().signal()).isEqualTo(W65c02Access.Signal.MEMORY_LOCK);
        }
        assertThat(bench.memory[0x10]).isEqualTo(0x80);
        assertThat(bench.registers().flag(W65c02Flags.NEGATIVE)).isTrue();
    }

    @Test
    void aCallAndItsReturnComeBackAfterTheCall() {
        W65c02Bench bench = W65c02Bench.running(0x20, 0x00, 0x03);
        bench.put(0x0300, 0x60);

        assertThat(bench.instruction()).isEqualTo(6);
        assertThat(bench.registers().pc()).isEqualTo(0x0300);
        assertThat(bench.instruction()).isEqualTo(6);
        assertThat(bench.registers().pc()).isEqualTo(0x0203);
        assertThat(bench.registers().s()).isEqualTo(0xFD);
    }

    @Test
    void breakPushesBAndAnInterruptDoesNot() {
        W65c02Bench broken = W65c02Bench.running(0xF8, 0x00);
        broken.put(0xFFFE, 0x00, 0x03);
        broken.instruction();
        assertThat(broken.instruction()).isEqualTo(7);
        assertThat(broken.memory[0x01FB]).isEqualTo(0x3C);
        assertThat(broken.memory[0x01FC]).isEqualTo(0x03);
        assertThat(broken.registers().flag(W65c02Flags.DECIMAL)).isFalse();

        W65c02Bench interrupted = interruptible(0xEA, 0xEA, 0xEA);
        interrupted.instruction();
        interrupted.instruction(W65c02Bench.INTERRUPT);
        assertThat(interrupted.instruction()).isEqualTo(7);
        assertThat(interrupted.registers().pc()).isEqualTo(0x0300);
        assertThat(interrupted.memory[0x01FB]).isEqualTo(W65c02Flags.ALWAYS_ONE);
        assertThat(interrupted.registers().flag(W65c02Flags.INTERRUPTS_DISABLED)).isTrue();
    }

    @Test
    void afterCliOneMoreInstructionRunsBeforeTheInterrupt() {
        W65c02Bench bench = interruptible(0xEA, 0xEA);

        bench.instruction(W65c02Bench.INTERRUPT);
        bench.instruction(W65c02Bench.INTERRUPT);
        assertThat(bench.registers().pc()).isEqualTo(0x0202);
        bench.instruction(W65c02Bench.INTERRUPT);
        assertThat(bench.core.state().sequence().kind()).isEqualTo(W65c02State.Kind.INTERRUPT);
    }

    @Test
    void theNonMaskableInterruptIsServedOnceEvenWithInterruptsDisabled() {
        W65c02Bench bench = W65c02Bench.running(0xEA, 0xEA, 0xEA);
        bench.put(0xFFFA, 0x00, 0x04);
        bench.put(0x0400, 0xEA, 0xEA);

        bench.cycles(1, W65c02Bench.NON_MASKABLE);
        bench.cycles(1);
        assertThat(bench.instruction()).isEqualTo(7);
        assertThat(bench.registers().pc()).isEqualTo(0x0400);
        bench.instructions(2);
        assertThat(bench.registers().pc()).isEqualTo(0x0402);
    }

    @Test
    void waiWaitsAndGoesOnWithoutServingWhenInterruptsAreDisabled() {
        W65c02Bench bench = W65c02Bench.running(0xCB, 0xEA);
        bench.cycles(20);
        assertThat(bench.core.state().mode()).isEqualTo(W65c02State.Mode.WAITING);
        assertThat(bench.registers().pc()).isEqualTo(0x0201);

        bench.cycles(1, W65c02Bench.INTERRUPT);
        bench.instruction(W65c02Bench.INTERRUPT);
        assertThat(bench.registers().pc()).isEqualTo(0x0202);
    }

    @Test
    void waiServesTheInterruptAtOnceWhenEnabled() {
        W65c02Bench bench = interruptible(0xCB);
        bench.cycles(20);
        bench.cycles(1, W65c02Bench.INTERRUPT);
        bench.instruction();
        assertThat(bench.registers().pc()).isEqualTo(0x0300);
        assertThat(bench.memory[0x01FC]).isEqualTo(0x02);
    }

    @Test
    void onlyAResetLeavesStp() {
        W65c02Bench bench = W65c02Bench.running(0xDB);
        bench.cycles(10);
        bench.cycles(1, W65c02Bench.INTERRUPT);
        bench.cycles(1, W65c02Bench.NON_MASKABLE);
        assertThat(bench.core.state().mode()).isEqualTo(W65c02State.Mode.STOPPED);

        bench.cycles(1, new W65c02Inputs(true, false, false, false));
        bench.cycles(7);
        assertThat(bench.registers().pc()).isEqualTo(W65c02Bench.PROGRAM);
        assertThat(bench.core.state().mode()).isEqualTo(W65c02State.Mode.RUNNING);
    }

    @Test
    void withoutReadyNothingMovesButTheNonMaskableInterruptIsNotLost() {
        W65c02Bench bench = W65c02Bench.running(0xA9, 0x42, 0xEA);
        bench.put(0xFFFA, 0x00, 0x04);
        bench.cycles(1);
        W65c02State before = bench.core.state();
        bench.cycles(5, W65c02Bench.HOLD);
        assertThat(bench.core.state()).isEqualTo(before);

        bench.cycles(1, new W65c02Inputs(false, true, false, true));
        bench.instruction();
        assertThat(bench.registers().a()).isEqualTo(0x42);
        bench.instructions(2);
        assertThat(bench.registers().pc()).isEqualTo(0x0400);
    }

    @Test
    void aNeededByteNobodyAnswersStopsTheProcessorUntilTheReset() {
        W65c02Bench bench = W65c02Bench.running(0xAD, 0x00, 0x60);
        bench.failures.put(0x6000, W65c02Bus.UNANSWERED);
        bench.cycles(10);

        assertThat(bench.core.state().mode()).isEqualTo(W65c02State.Mode.STOPPED_BY_PROBLEM);
        assertThat(bench.core.state().problem())
                .contains(new W65c02Problem(W65c02Problem.Kind.UNANSWERED_READ, 0x6000));
        assertThat(bench.core.lastAccess().address()).isEqualTo(0x6000);
        bench.core.reset();
        assertThat(bench.core.state().problem()).isEmpty();
    }

    @Test
    void aDroppedByteNobodyAnswersIsNoProblem() {
        W65c02Bench bench = W65c02Bench.running(0xE8);
        bench.failures.put(0x0201, W65c02Bus.UNDEFINED);
        bench.instruction();

        assertThat(bench.registers().x()).isEqualTo(1);
        assertThat(bench.core.state().problem()).isEmpty();
        assertThat(bench.core.lastAccess().value()).isEqualTo(W65c02Access.UNKNOWN);
    }

    @Test
    void aStateRestoredInTheMiddleOfAnInstructionGoesOnTheSame() {
        W65c02Bench bench = W65c02Bench.running(0xEE, 0x00, 0x10);
        bench.cycles(4);
        W65c02State middle = bench.core.state();
        bench.cycles(2);
        W65c02State end = bench.core.state();
        bench.memory[0x1000] = 0;

        bench.core.restore(middle);
        assertThat(bench.core.state()).isEqualTo(middle);
        bench.cycles(2);
        assertThat(bench.core.state()).isEqualTo(end);
        assertThat(bench.memory[0x1000]).isEqualTo(1);
    }

    /** CLI and then {@code bytes}, with the interrupts going to 0300. */
    private static W65c02Bench interruptible(int... bytes) {
        W65c02Bench bench = W65c02Bench.running(0x58);
        bench.put(W65c02Bench.PROGRAM + 1, bytes);
        bench.put(0xFFFE, 0x00, 0x03);
        return bench;
    }
}
