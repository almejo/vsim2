package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.RA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.SP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.DATA;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Every instruction of 16 bits against the one of 32 it stands for, with every register and every immediate; every
 * other pattern is illegal.
 */
class Rv32CompressedTest {

    private static final int HALVES = 0x10000;

    /** The instruction of 32 bits of each legal one of 16. */
    private final Map<Integer, Integer> legal = new HashMap<>();

    private void means(int half, int word) {
        assertThat(legal.put(half, word)).as("two forms for %04x", half).isNull();
    }

    @Test
    void everyHalfIsItsLongInstructionOrIsIllegal() {
        quadrantZero();
        quadrantOneImmediates();
        quadrantOneOperations();
        quadrantOneJumps();
        quadrantTwo();
        for (int half = 0; half < HALVES; half++) {
            if ((half & 3) != 3) {
                assertThat(Rv32Compressed.expand(half)).as("%04x", half)
                        .isEqualTo(legal.getOrDefault(half, Rv32Compressed.ILLEGAL));
            }
        }
    }

    private void quadrantZero() {
        for (int target = 8; target < 16; target++) {
            for (int immediate = 4; immediate < 1024; immediate += 4) {
                means(Rv32Assembler.cAddi4spn(target, immediate), Rv32Assembler.addi(target, SP, immediate));
            }
            for (int base = 8; base < 16; base++) {
                for (int offset = 0; offset < 128; offset += 4) {
                    means(Rv32Assembler.cLw(target, offset, base), Rv32Assembler.lw(target, offset, base));
                    means(Rv32Assembler.cSw(target, offset, base), Rv32Assembler.sw(target, offset, base));
                }
            }
        }
    }

    private void quadrantOneImmediates() {
        for (int immediate = -32; immediate < 32; immediate++) {
            for (int register = 0; register < 32; register++) {
                means(Rv32Assembler.cAddi(register, immediate),
                        Rv32Assembler.addi(register, register, immediate));
                means(Rv32Assembler.cLi(register, immediate), Rv32Assembler.addi(register, ZERO, immediate));
                if (register != SP && immediate != 0) {
                    means(Rv32Assembler.cLui(register, immediate),
                            Rv32Assembler.lui(register, immediate & 0xFFFFF));
                }
            }
            if (immediate != 0) {
                means(Rv32Assembler.cAddi16sp(immediate * 16), Rv32Assembler.addi(SP, SP, immediate * 16));
            }
        }
    }

    private void quadrantOneOperations() {
        for (int target = 8; target < 16; target++) {
            for (int amount = 0; amount < 32; amount++) {
                means(Rv32Assembler.cSmallImmediate(0, target, amount),
                        Rv32Assembler.operationImmediate(5, target, target, amount));
                means(Rv32Assembler.cSmallImmediate(1, target, amount),
                        Rv32Assembler.operationImmediate(5, target, target, 0x400 | amount));
            }
            for (int immediate = -32; immediate < 32; immediate++) {
                means(Rv32Assembler.cSmallImmediate(2, target, immediate),
                        Rv32Assembler.operationImmediate(7, target, target, immediate));
            }
            for (int source = 8; source < 16; source++) {
                means(Rv32Assembler.cSmallRegisters(0, target, source),
                        Rv32Assembler.operation(0x20, 0, target, target, source));
                means(Rv32Assembler.cSmallRegisters(1, target, source),
                        Rv32Assembler.operation(0, 4, target, target, source));
                means(Rv32Assembler.cSmallRegisters(2, target, source),
                        Rv32Assembler.operation(0, 6, target, target, source));
                means(Rv32Assembler.cSmallRegisters(3, target, source),
                        Rv32Assembler.operation(0, 7, target, target, source));
            }
        }
    }

    private void quadrantOneJumps() {
        for (int offset = -2048; offset < 2048; offset += 2) {
            means(Rv32Assembler.cJ(offset), Rv32Assembler.jal(ZERO, offset));
            means(Rv32Assembler.cJal(offset), Rv32Assembler.jal(RA, offset));
        }
        for (int source = 8; source < 16; source++) {
            for (int offset = -256; offset < 256; offset += 2) {
                means(Rv32Assembler.cBeqz(source, offset), Rv32Assembler.beq(source, ZERO, offset));
                means(Rv32Assembler.cBnez(source, offset), Rv32Assembler.bne(source, ZERO, offset));
            }
        }
    }

    private void quadrantTwo() {
        for (int register = 0; register < 32; register++) {
            for (int amount = 0; amount < 32; amount++) {
                means(Rv32Assembler.cSlli(register, amount),
                        Rv32Assembler.operationImmediate(1, register, register, amount));
            }
            for (int offset = 0; offset < 256; offset += 4) {
                means(Rv32Assembler.cSwsp(register, offset), Rv32Assembler.sw(register, offset, SP));
                if (register != ZERO) {
                    means(Rv32Assembler.cLwsp(register, offset), Rv32Assembler.lw(register, offset, SP));
                }
            }
            for (int source = 1; source < 32; source++) {
                means(Rv32Assembler.cMv(register, source), Rv32Assembler.add(register, ZERO, source));
                means(Rv32Assembler.cAdd(register, source), Rv32Assembler.add(register, register, source));
            }
            if (register != ZERO) {
                means(Rv32Assembler.cJr(register), Rv32Assembler.jalr(ZERO, 0, register));
                means(Rv32Assembler.cJalr(register), Rv32Assembler.jalr(RA, 0, register));
            }
        }
        means(Rv32Assembler.C_EBREAK, Rv32Assembler.EBREAK);
    }

    @Test
    void aShortInstructionRunsAsItsLongOneAndAdvancesTwo() {
        assertSameAsLong(Rv32Assembler.cAddi(A0, -3), Rv32Assembler.addi(A0, A0, -3));
        assertSameAsLong(Rv32Assembler.cMv(A0, A1), Rv32Assembler.add(A0, ZERO, A1));
        assertSameAsLong(Rv32Assembler.cSwsp(A1, 12), Rv32Assembler.sw(A1, 12, SP));
        assertSameAsLong(Rv32Assembler.cLw(A1, 4, A0), Rv32Assembler.lw(A1, 4, A0));
        assertSameAsLong(Rv32Assembler.cSmallRegisters(0, A0, A1), Rv32Assembler.operation(0x20, 0, A0, A0, A1));
    }

    private static void assertSameAsLong(int half, int word) {
        Rv32Bench shorter = prepared().halves(half);
        Rv32Bench longer = prepared().program(word);
        assertThat(shorter.instruction()).isEqualTo(longer.instruction());
        assertThat(shorter.state().registers()).isEqualTo(longer.state().registers());
        assertThat(shorter.bus.at(DATA + 12)).isEqualTo(longer.bus.at(DATA + 12));
        assertThat(shorter.pc()).isEqualTo(START + 2);
        assertThat(longer.pc()).isEqualTo(START + 4);
    }

    private static Rv32Bench prepared() {
        Rv32Bench bench = new Rv32Bench().register(A0, DATA).register(A1, 0x1234).register(SP, DATA);
        bench.bus.load(DATA, 1, 2, 3, 4);
        return bench;
    }

    @Test
    void aShortCallReturnsToTheNextHalf() {
        Rv32Bench call = new Rv32Bench().halves(Rv32Assembler.cJal(0x40));
        call.instruction();
        assertThat(call.pc()).isEqualTo(START + 0x40);
        assertThat(call.register(RA)).isEqualTo(START + 2);
        Rv32Bench throughRegister = new Rv32Bench().halves(Rv32Assembler.C_NOP, Rv32Assembler.cJalr(RA))
                .register(RA, 0x2000);
        throughRegister.steps(2);
        assertThat(throughRegister.pc()).isEqualTo(0x2000);
        assertThat(throughRegister.register(RA)).isEqualTo(START + 4);
    }

    @Test
    void aHintDoesNothingButGoOn() {
        Rv32Bench bench = new Rv32Bench().halves(Rv32Assembler.cAddi(ZERO, 5), Rv32Assembler.cAddi(A0, 0),
                Rv32Assembler.cLi(ZERO, 7), Rv32Assembler.cLui(ZERO, 3), Rv32Assembler.cMv(ZERO, A0),
                Rv32Assembler.cAdd(ZERO, A0), Rv32Assembler.cSlli(ZERO, 4), Rv32Assembler.cSlli(A0, 0))
                .register(A0, 99);
        Rv32Registers before = bench.state().registers();
        assertThat(bench.instructions(8)).containsOnly(1);
        assertThat(bench.state().registers()).isEqualTo(before);
        assertThat(bench.pc()).isEqualTo(START + 16);
    }

    @Test
    void anIllegalShortInstructionSaysItsSixteenBits() {
        int reservedAdd = 0b100_1_11_000_00_000_01;
        Rv32Bench bench = new Rv32Bench().halves(Rv32Assembler.C_NOP, reservedAdd);
        bench.steps(2);
        bench.assertTrap(Rv32Cause.ILLEGAL_INSTRUCTION, START + 2, reservedAdd);
        Rv32Bench empty = new Rv32Bench();
        empty.step().assertTrap(Rv32Cause.ILLEGAL_INSTRUCTION, START, 0);
    }

    @Test
    void aShortBreakIsABreak() {
        Rv32Bench bench = new Rv32Bench().halves(Rv32Assembler.C_EBREAK);
        bench.step().assertTrap(Rv32Cause.BREAKPOINT, START, 0);
    }
}
