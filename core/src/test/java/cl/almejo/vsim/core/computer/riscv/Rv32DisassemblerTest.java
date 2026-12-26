package cl.almejo.vsim.core.computer.riscv;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The official names of the instructions, with the ABI names of the registers. */
class Rv32DisassemblerTest {

    private static final int ADDRESS = 0x1000;

    private static void assertFull(int word, String expected) {
        assertThat(Rv32Disassembler.name(new Rv32State.Instruction(ADDRESS, word,
                Rv32State.Instruction.Form.FULL))).isEqualTo(expected);
    }

    private static void assertCompressed(int half, String expected) {
        assertThat(Rv32Disassembler.name(new Rv32State.Instruction(ADDRESS, half,
                Rv32State.Instruction.Form.COMPRESSED))).isEqualTo(expected);
    }

    @Test
    void theInstructionsOfTheBase() {
        assertFull(0x12345537, "lui a0,0x12345");
        assertFull(0xFFFFF297, "auipc t0,0xfffff");
        assertFull(Rv32Assembler.jal(1, -16), "jal ra,0xff0");
        assertFull(Rv32Assembler.jalr(0, 0, 1), "jalr zero,0(ra)");
        assertFull(Rv32Assembler.branch(6, 10, 31, 32), "bltu a0,t6,0x1020");
        assertFull(Rv32Assembler.lbu(28, -1, 2), "lbu t3,-1(sp)");
        assertFull(Rv32Assembler.sh(8, 2047, 3), "sh s0,2047(gp)");
        assertFull(Rv32Assembler.addi(4, 18, -2048), "addi tp,s2,-2048");
        assertFull(Rv32Assembler.operationImmediate(5, 27, 17, 0x41F), "srai s11,a7,31");
        assertFull(Rv32Assembler.operation(0x20, 0, 5, 6, 7), "sub t0,t1,t2");
        assertFull(0x0FF0000F, "fence iorw,iorw");
        assertFull(0x0120000F, "fence w,r");
        assertFull(0x0000000F, "fence 0,0");
        assertFull(Rv32Assembler.FENCE_I, "fence.i");
        assertFull(Rv32Assembler.ECALL, "ecall");
        assertFull(Rv32Assembler.EBREAK, "ebreak");
    }

    @Test
    void theInstructionsOfTheMachine() {
        assertFull(Rv32Assembler.MRET, "mret");
        assertFull(Rv32Assembler.WFI, "wfi");
        assertFull(Rv32Assembler.csr(1, 10, Rv32Csr.MSTATUS, 11), "csrrw a0,mstatus,a1");
        assertFull(Rv32Assembler.csr(2, 10, 0xB9F, 0), "csrrs a0,mhpmcounter31h,zero");
        assertFull(Rv32Assembler.csr(3, 0, 0x7C0, 11), "csrrc zero,0x7c0,a1");
        assertFull(Rv32Assembler.csr(5, 0, Rv32Csr.MIE, 31), "csrrwi zero,mie,31");
        assertFull(Rv32Assembler.csr(6, 10, Rv32Csr.TIME, 0), "csrrsi a0,time,0");
        assertFull(Rv32Assembler.csr(7, 10, Rv32Csr.MCYCLE, 1), "csrrci a0,mcycle,1");
    }

    @Test
    void theInstructionsOfMAndA() {
        assertFull(Rv32Assembler.operation(1, 2, 10, 11, 12), "mulhsu a0,a1,a2");
        assertFull(Rv32Assembler.operation(1, 7, 10, 11, 12), "remu a0,a1,a2");
        assertFull(Rv32Assembler.lr(10, 11), "lr.w a0,(a1)");
        assertFull(Rv32Assembler.sc(10, 12, 11), "sc.w a0,a2,(a1)");
        assertFull(Rv32Assembler.atomic(28, 0, 10, 12, 11), "amomaxu.w a0,a2,(a1)");
        assertFull(Rv32Assembler.atomic(0, 1, 10, 12, 11), "amoadd.w.rl a0,a2,(a1)");
        assertFull(Rv32Assembler.atomic(0, 2, 10, 12, 11), "amoadd.w.aq a0,a2,(a1)");
        assertFull(Rv32Assembler.atomic(0, 3, 10, 12, 11), "amoadd.w.aqrl a0,a2,(a1)");
    }

    @Test
    void theShortInstructionsHaveTheirOwnNames() {
        assertCompressed(0x0001, "c.nop");
        assertCompressed(0x1141, "c.addi sp,-16");
        assertCompressed(0x0800, "c.addi4spn s0,sp,16");
        assertCompressed(0x7139, "c.addi16sp sp,-64");
        assertCompressed(0x4501, "c.li a0,0");
        assertCompressed(Rv32Assembler.cLui(10, -1), "c.lui a0,0xfffff");
        assertCompressed(0x411C, "c.lw a5,0(a0)");
        assertCompressed(0xC11C, "c.sw a5,0(a0)");
        assertCompressed(0x40B2, "c.lwsp ra,12(sp)");
        assertCompressed(0xC606, "c.swsp ra,12(sp)");
        assertCompressed(0x8082, "c.jr ra");
        assertCompressed(0x9782, "c.jalr a5");
        assertCompressed(0x853E, "c.mv a0,a5");
        assertCompressed(Rv32Assembler.cAdd(10, 15), "c.add a0,a5");
        assertCompressed(0xA001, "c.j 0x1000");
        assertCompressed(Rv32Assembler.cJal(-2), "c.jal 0xffe");
        assertCompressed(Rv32Assembler.cBeqz(8, 4), "c.beqz s0,0x1004");
        assertCompressed(Rv32Assembler.cBnez(8, 4), "c.bnez s0,0x1004");
        assertCompressed(Rv32Assembler.cSlli(10, 3), "c.slli a0,3");
        assertCompressed(Rv32Assembler.cSmallImmediate(0, 10, 3), "c.srli a0,3");
        assertCompressed(Rv32Assembler.cSmallImmediate(1, 10, 3), "c.srai a0,3");
        assertCompressed(Rv32Assembler.cSmallImmediate(2, 10, -3), "c.andi a0,-3");
        assertCompressed(Rv32Assembler.cSmallRegisters(0, 10, 11), "c.sub a0,a1");
        assertCompressed(Rv32Assembler.cSmallRegisters(3, 10, 11), "c.and a0,a1");
        assertCompressed(0x9002, "c.ebreak");
    }

    @Test
    void whatIsNotAnInstructionSaysSoWithItsBits() {
        assertFull(0xFFFFFFFF, "illegal 0xffffffff");
        assertCompressed(0, "illegal 0x0000");
        assertCompressed(0x9C01, "illegal 0x9c01");
    }

    @Test
    void noInstructionHasNoName() {
        assertThat(Rv32Disassembler.name(new Rv32Bench().state().instruction())).isEmpty();
    }
}
