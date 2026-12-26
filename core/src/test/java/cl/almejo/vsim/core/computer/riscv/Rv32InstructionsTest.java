package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A2;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.RA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The whole of RV32I and M but the memory: each result against its definition in exact arithmetic. */
class Rv32InstructionsTest {

    private static final int[] LIMITS = {
        0, 1, 2, 3, 7, 31, 32, 33, 0x7FF, 0x800, 0xFFFF, 0x10000, 0x12345678, 0x55555555, 0xAAAAAAAA,
        Integer.MAX_VALUE - 1, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE + 1, -2048, -33, -7, -2, -1
    };
    private static final int[] IMMEDIATES = {-2048, -2047, -1000, -1, 0, 1, 5, 31, 1024, 2046, 2047};

    /** An operation by its definition, on the two operands with their sign. */
    private interface Definition {
        BigInteger of(BigInteger first, BigInteger second);
    }

    private record Operation(String name, int function7, int function3, Definition definition) {
    }

    private static final List<Operation> OPERATIONS = List.of(
            new Operation("ADD", 0, 0, BigInteger::add),
            new Operation("SUB", 0x20, 0, BigInteger::subtract),
            new Operation("SLL", 0, 1, (first, second) -> first.shiftLeft(amount(second))),
            new Operation("SLT", 0, 2, (first, second) -> flag(first.compareTo(second) < 0)),
            new Operation("SLTU", 0, 3, (first, second) -> flag(unsigned(first).compareTo(unsigned(second)) < 0)),
            new Operation("XOR", 0, 4, BigInteger::xor),
            new Operation("SRL", 0, 5, (first, second) -> unsigned(first).shiftRight(amount(second))),
            new Operation("SRA", 0x20, 5, (first, second) -> first.shiftRight(amount(second))),
            new Operation("OR", 0, 6, BigInteger::or),
            new Operation("AND", 0, 7, BigInteger::and),
            new Operation("MUL", 1, 0, BigInteger::multiply),
            new Operation("MULH", 1, 1, (first, second) -> high(first.multiply(second))),
            new Operation("MULHSU", 1, 2, (first, second) -> high(first.multiply(unsigned(second)))),
            new Operation("MULHU", 1, 3, (first, second) -> high(unsigned(first).multiply(unsigned(second)))),
            new Operation("DIV", 1, 4, (first, second) -> quotient(first, second)),
            new Operation("DIVU", 1, 5, (first, second) -> quotient(unsigned(first), unsigned(second))),
            new Operation("REM", 1, 6, (first, second) -> remainder(first, second)),
            new Operation("REMU", 1, 7, (first, second) -> remainder(unsigned(first), unsigned(second))));

    private static BigInteger unsigned(BigInteger value) {
        return value.mod(BigInteger.ONE.shiftLeft(32));
    }

    private static int amount(BigInteger value) {
        return value.intValue() & 31;
    }

    private static BigInteger flag(boolean condition) {
        return condition ? BigInteger.ONE : BigInteger.ZERO;
    }

    private static BigInteger high(BigInteger product) {
        return product.shiftRight(32);
    }

    /** All ones when dividing by 0; the overflow (the lowest number by -1) wraps by itself. */
    private static BigInteger quotient(BigInteger first, BigInteger second) {
        return second.signum() == 0 ? BigInteger.ONE.negate() : first.divide(second);
    }

    private static BigInteger remainder(BigInteger first, BigInteger second) {
        return second.signum() == 0 ? first : first.remainder(second);
    }

    @Test
    void everyOperationOnRegistersGivesItsExactResult() {
        for (Operation operation : OPERATIONS) {
            int word = Rv32Assembler.operation(operation.function7, operation.function3, A2, A0, A1);
            for (int first : LIMITS) {
                for (int second : LIMITS) {
                    Rv32Bench bench = new Rv32Bench().program(word).register(A0, first).register(A1, second);
                    assertThat(bench.instruction()).isOne();
                    assertThat(bench.register(A2)).as("%s %d %d", operation.name, first, second)
                            .isEqualTo(result(operation, first, second));
                    assertThat(bench.pc()).isEqualTo(START + 4);
                }
            }
        }
    }

    private static int result(Operation operation, int first, int second) {
        return operation.definition.of(BigInteger.valueOf(first), BigInteger.valueOf(second)).intValue();
    }

    @Test
    void theOperationsWithAnImmediateDoTheSameWithItsSign() {
        for (Operation operation : OPERATIONS) {
            boolean shift = operation.function3 == 1 || operation.function3 == 5;
            if (operation.function7 != 0 || shift) {
                continue;
            }
            for (int immediate : IMMEDIATES) {
                for (int first : LIMITS) {
                    int word = Rv32Assembler.operationImmediate(operation.function3, A2, A0, immediate);
                    assertThat(resultOf(word, first)).as("%sI %d %d", operation.name, first, immediate)
                            .isEqualTo(result(operation, first, immediate));
                }
            }
        }
    }

    @Test
    void theShiftsByAConstantDoEveryAmount() {
        for (int amount = 0; amount < 32; amount++) {
            for (int first : LIMITS) {
                assertThat(resultOf(Rv32Assembler.operationImmediate(1, A2, A0, amount), first))
                        .isEqualTo(first << amount);
                assertThat(resultOf(Rv32Assembler.operationImmediate(5, A2, A0, amount), first))
                        .isEqualTo(first >>> amount);
                assertThat(resultOf(Rv32Assembler.operationImmediate(5, A2, A0, 0x400 | amount), first))
                        .isEqualTo(first >> amount);
            }
        }
    }

    private static int resultOf(int word, int first) {
        Rv32Bench bench = new Rv32Bench().program(word).register(A0, first);
        bench.instruction();
        return bench.register(A2);
    }

    @Test
    void theUpperImmediatesLoadAndAddToThePc() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.lui(A0, 0xFFFFF), Rv32Assembler.auipc(A1, 0x80000),
                Rv32Assembler.auipc(A2, 0x00001));
        bench.instructions(3);
        assertThat(bench.register(A0)).isEqualTo(0xFFFFF000);
        assertThat(bench.register(A1)).isEqualTo(0x80000000 + START + 4);
        assertThat(bench.register(A2)).isEqualTo(0x1000 + START + 8);
    }

    @Test
    void everyBranchJumpsExactlyWhenItsConditionHolds() {
        for (int first : LIMITS) {
            for (int second : LIMITS) {
                assertBranch(0, first, second, first == second);
                assertBranch(1, first, second, first != second);
                assertBranch(4, first, second, first < second);
                assertBranch(5, first, second, first >= second);
                assertBranch(6, first, second, Integer.toUnsignedLong(first) < Integer.toUnsignedLong(second));
                assertBranch(7, first, second, Integer.toUnsignedLong(first) >= Integer.toUnsignedLong(second));
            }
        }
    }

    private static void assertBranch(int function3, int first, int second, boolean taken) {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.branch(function3, A0, A1, -0x20))
                .register(A0, first).register(A1, second);
        bench.instruction();
        assertThat(bench.pc()).as("branch %d with %d and %d", function3, first, second)
                .isEqualTo(taken ? START - 0x20 : START + 4);
    }

    @Test
    void theOffsetsOfBranchesAndJumpsReachBothEnds() {
        for (int offset : new int[] {-4096, -2050, -2048, -32, -2, 2, 4, 30, 32, 2046, 2048, 4094}) {
            assertThat(pcAfter(Rv32Assembler.beq(ZERO, ZERO, offset))).isEqualTo(START + offset);
        }
        for (int offset : new int[] {-1048576, -4096, -2048, -2, 2, 2046, 2048, 4096, 0xFF000, 1048574}) {
            assertThat(pcAfter(Rv32Assembler.jal(RA, offset))).isEqualTo(START + offset);
        }
    }

    private static int pcAfter(int word) {
        Rv32Bench bench = new Rv32Bench().program(word);
        bench.instruction();
        return bench.pc();
    }

    @Test
    void theJumpsLeaveTheReturnAddressAndJalrDropsBitZero() {
        Rv32Bench call = new Rv32Bench().program(Rv32Assembler.jal(RA, 0x100));
        call.instruction();
        assertThat(call.register(RA)).isEqualTo(START + 4);
        Rv32Bench throughRegister = new Rv32Bench().program(Rv32Assembler.jalr(RA, -1, RA)).register(RA, 0x2006);
        throughRegister.instruction();
        assertThat(throughRegister.pc()).isEqualTo(0x2004);
        assertThat(throughRegister.register(RA)).isEqualTo(START + 4);
    }

    @Test
    void theRegisterZeroStaysZero() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.addi(ZERO, ZERO, 5), Rv32Assembler.lui(ZERO, 1),
                Rv32Assembler.lw(ZERO, 0, A0), Rv32Assembler.amoadd(ZERO, A0, A0), Rv32Assembler.jal(ZERO, 4),
                Rv32Assembler.add(A1, ZERO, ZERO)).register(A0, Rv32Bench.DATA).register(A1, 9);
        bench.bus.load(Rv32Bench.DATA, 77);
        for (int index = 0; index < 5; index++) {
            bench.instruction();
            assertThat(bench.register(ZERO)).isZero();
            assertThat(bench.state().progress().changedRegister()).isZero();
        }
        bench.instruction();
        assertThat(bench.register(A1)).isZero();
        assertThat(bench.state().progress().changedRegister()).isEqualTo(A1);
    }

    @Test
    void everyFormOfFenceGoesOn() {
        int everyField = 0xFFFF8F8F;
        Rv32Bench bench = new Rv32Bench().program(0x0FF0000F, 0x8330000F, 0x0100000F, everyField,
                Rv32Assembler.FENCE_I);
        assertThat(bench.instructions(5)).containsOnly(1);
        assertThat(bench.pc()).isEqualTo(START + 20);
        assertThat(bench.register(31)).isZero();
    }

    @Test
    void callsAndBreaksTrapWithTheirCause() {
        Rv32Bench call = new Rv32Bench().program(Rv32Assembler.ECALL);
        call.instruction();
        call.assertTrap(Rv32Cause.CALL_FROM_MACHINE, START, 0);
        Rv32Bench stop = new Rv32Bench().program(Rv32Assembler.NOP, Rv32Assembler.EBREAK);
        stop.instructions(2);
        stop.assertTrap(Rv32Cause.BREAKPOINT, START + 4, 0);
    }

    @Test
    void whatIsNotAnInstructionIsIllegalAndSaysItsBits() {
        int[] words = {
            0xFFFFFFFF,
            Rv32Assembler.operation(0x02, 0, A0, A1, A2),               // no such operation
            Rv32Assembler.operation(0x20, 1, A0, A1, A2),
            Rv32Assembler.operationImmediate(1, A0, A1, 0x20),          // shift by 32
            Rv32Assembler.operationImmediate(5, A0, A1, 0x420),
            Rv32Assembler.load(3, A0, 0, A1), Rv32Assembler.load(6, A0, 0, A1), Rv32Assembler.load(7, A0, 0, A1),
            Rv32Assembler.store(3, A0, 0, A1), Rv32Assembler.store(4, A0, 0, A1),
            Rv32Assembler.branch(2, A0, A1, 8), Rv32Assembler.branch(3, A0, A1, 8),
            Rv32Assembler.immediate(0, A0, 1, A1, 0x67),                // JALR with another function
            Rv32Assembler.immediate(0, A0, 2, A1, 0x0F),                // MISC-MEM with another function
            Rv32Assembler.immediate(0, A0, 0, A1, 0x73),                // ECALL with registers
            Rv32Assembler.atomic(2, 0, A0, A1, A2),                     // LR with a second source
            Rv32Assembler.atomic(5, 0, A0, A1, A2),
            Rv32Assembler.registers(0, A0, A1, 3, A2, 0x2F),            // atomic of 64 bits
            Rv32Assembler.immediate(0, A0, 2, A1, 0x07),                // FLW
            Rv32Assembler.registers(0, 0, 0, 0, 0, 0x3B),               // an operation of RV64
            0x0000001F                                                  // the start of a longer instruction
        };
        for (int word : words) {
            Rv32Bench bench = new Rv32Bench().program(word);
            bench.instruction();
            bench.assertTrap(Rv32Cause.ILLEGAL_INSTRUCTION, START, word);
        }
    }
}
