package cl.almejo.vsim.core.computer.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** What is wrong stops the processor and says what and where; a reset starts it again. */
class Sm83ProblemsTest {

    private static final int START = 0xC000;

    @Test
    void everyIllegalOpcodeStopsWithItsAddress() {
        for (int opcode : Sm83Bench.ILLEGAL_OPCODES) {
            Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START)).load(START, opcode);
            bench.cycle();
            assertThat(bench.state().mode()).isEqualTo(Sm83State.Mode.STOPPED_BY_PROBLEM);
            assertThat(bench.state().problem())
                    .isEqualTo(new Sm83Problem(Sm83Problem.Kind.ILLEGAL_OPCODE, START));
        }
    }

    @Test
    void stoppedByAProblemItNeverTouchesTheBusAgainUntilAReset() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).a(5)).load(START, 0xD3);
        bench.cycle();
        for (int index = 0; index < 10; index++) {
            bench.interruptsRequested = 0b11111;
            bench.cycle();
        }
        assertThat(bench.bus.reads() + bench.bus.writes()).isOne();
        assertThat(bench.state().registers().a()).isEqualTo(5);
        bench.core.reset();
        assertThat(bench.state()).extracting(Sm83State::mode, Sm83State::problem)
                .containsExactly(Sm83State.Mode.RUNNING, null);
        assertThat(bench.state().registers().a()).isZero();
    }

    @Test
    void aReadThatNobodyAnswersStopsWithTheAddressRead() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).hl(0x8000).a(3)).load(START, 0x7E);
        bench.bus.answer(0x8000, Sm83Bus.UNANSWERED);
        bench.instruction();
        assertThat(bench.state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.UNANSWERED_READ, 0x8000));
        assertThat(bench.state().registers().a()).isEqualTo(3);
    }

    @Test
    void aConflictOrAnUndefinedReadStopsWithItsKind() {
        Sm83Bench conflict = new Sm83Bench().start(Sm83StartState.at(START));
        conflict.bus.answer(START, Sm83Bus.CONFLICT);
        conflict.cycle();
        assertThat(conflict.state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.CONFLICT_READ, START));
        assertThat(conflict.state().registers().pc()).isEqualTo(START);
        Sm83Bench undefined = new Sm83Bench().start(Sm83StartState.at(START)).load(START, 0x06);
        undefined.bus.answer(START + 1, Sm83Bus.UNDEFINED);
        undefined.instruction();
        assertThat(undefined.state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.UNDEFINED_READ, START + 1));
    }

    @Test
    void withReadFfAnUnansweredReadIsFfButAConflictStillStops() {
        Sm83Options readFf = new Sm83Options(START, Sm83Options.StartRegisters.ZERO, true);
        Sm83Bench bench = new Sm83Bench(readFf).start(Sm83StartState.at(START).hl(0x8000)).load(START, 0x7E, 0x7E);
        bench.bus.answer(0x8000, Sm83Bus.UNANSWERED);
        bench.instruction();
        assertThat(bench.state().registers().a()).isEqualTo(0xFF);
        assertThat(bench.state().problem()).isNull();
        bench.bus.answer(0x8000, Sm83Bus.CONFLICT);
        bench.instruction();
        assertThat(bench.state().problem()).isEqualTo(new Sm83Problem(Sm83Problem.Kind.CONFLICT_READ, 0x8000));
    }

    @Test
    void theInstructionOfAProblemIsTheOneThatRead() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(START).sp(0x9000)).load(START, 0xC9);
        bench.bus.answer(0x9001, Sm83Bus.UNANSWERED);
        bench.instruction();
        assertThat(bench.state().instruction()).extracting(Sm83State.Instruction::address,
                Sm83State.Instruction::opcode, Sm83State.Instruction::cycle).containsExactly(START, 0xC9, 3);
        assertThat(bench.state().registers().sp()).isEqualTo(0x9001);
    }
}
