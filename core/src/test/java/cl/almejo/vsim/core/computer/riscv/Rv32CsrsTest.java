package cl.almejo.vsim.core.computer.riscv;

import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A0;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.A1;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.NOP;
import static cl.almejo.vsim.core.computer.riscv.Rv32Assembler.ZERO;
import static cl.almejo.vsim.core.computer.riscv.Rv32Bench.START;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The control registers: which ones exist, what they keep, who may use them, and the counters. */
class Rv32CsrsTest {

    private static final int ADDRESSES = 0x1000;
    private static final int MSTATUS_BITS = 0x00221888;
    private static final int INTERRUPT_BITS = 0x888;
    private static final int RV32IMAC_WITH_USER = 0x40101105;

    /** Written here from the design, so that the core's own list is checked. */
    private static Set<Integer> expectedAddresses() {
        Set<Integer> addresses = new HashSet<>(List.of(0x300, 0x301, 0x304, 0x305, 0x306, 0x30A, 0x310, 0x31A,
                0x340, 0x341, 0x342, 0x343, 0x344, 0xB00, 0xB02, 0xB80, 0xB82, 0xC00, 0xC02, 0xC80, 0xC82,
                0xF11, 0xF12, 0xF13, 0xF14, 0xF15));
        for (int counter = 3; counter < 32; counter++) {
            addresses.addAll(List.of(0xB00 + counter, 0xB80 + counter, 0x320 + counter));
        }
        return addresses;
    }

    private static boolean isIllegal(Rv32Bench bench) {
        bench.instruction();
        return bench.state().problem().map(problem -> problem.cause() == Rv32Cause.ILLEGAL_INSTRUCTION
                && problem.value() == bench.bus.at(START)).orElse(false);
    }

    @Test
    void everyRegisterOfTheDesignExistsAndNoOther() {
        Set<Integer> expected = expectedAddresses();
        assertThat(Rv32Csr.addresses()).containsExactlyInAnyOrderElementsOf(expected);
        for (int address = 0; address < ADDRESSES; address++) {
            Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.csrRead(A0, address));
            assertThat(isIllegal(bench)).as("%03x", address).isEqualTo(!expected.contains(address));
            assertThat(bench.state().csr(address).isPresent()).isEqualTo(expected.contains(address));
        }
    }

    @Test
    void writingAReadOnlyRegisterIsIllegalButReadingItWithSetIsNot() {
        for (int address : List.of(Rv32Csr.CYCLE, Rv32Csr.INSTRETH, Rv32Csr.MHARTID, Rv32Csr.MVENDORID)) {
            assertThat(isIllegal(new Rv32Bench().program(Rv32Assembler.csrWrite(address, ZERO)))).isTrue();
            assertThat(isIllegal(new Rv32Bench().program(Rv32Assembler.csr(2, ZERO, address, A0)))).isTrue();
            assertThat(isIllegal(new Rv32Bench().program(Rv32Assembler.csr(7, A0, address, 1)))).isTrue();
            assertThat(isIllegal(new Rv32Bench().program(Rv32Assembler.csr(5, A0, address, 0)))).isTrue();
            assertThat(isIllegal(new Rv32Bench().program(Rv32Assembler.csr(3, A0, address, ZERO)))).isFalse();
            assertThat(isIllegal(new Rv32Bench().program(Rv32Assembler.csr(6, A0, address, 0)))).isFalse();
        }
    }

    @Test
    void theSixInstructionsGiveTheOldValueAndWriteTheNewOne() {
        assertInstruction(1, A1, 0x0FF0);
        assertInstruction(2, A1, 0x0F0F | 0x0FF0);
        assertInstruction(3, A1, 0x0F0F & ~0x0FF0);
        assertInstruction(5, 0x15, 0x15);
        assertInstruction(6, 0x15, 0x0F0F | 0x15);
        assertInstruction(7, 0x15, 0x0F0F & ~0x15);
        assertInstruction(2, ZERO, 0x0F0F);
        assertInstruction(1, ZERO, 0);
    }

    private static void assertInstruction(int function3, int source, int expected) {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.csr(function3, A0, Rv32Csr.MSCRATCH, source))
                .csr(Rv32Csr.MSCRATCH, 0x0F0F).register(A1, 0x0FF0);
        assertThat(bench.instruction()).isOne();
        assertThat(bench.register(A0)).isEqualTo(0x0F0F);
        assertThat(bench.readCsr(Rv32Csr.MSCRATCH)).isEqualTo(expected);
    }

    @Test
    void theSourceMayBeTheTarget() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.csr(1, A0, Rv32Csr.MSCRATCH, A0))
                .csr(Rv32Csr.MSCRATCH, 7).register(A0, 9);
        bench.instruction();
        assertThat(bench.register(A0)).isEqualTo(7);
        assertThat(bench.readCsr(Rv32Csr.MSCRATCH)).isEqualTo(9);
    }

    @Test
    void eachRegisterKeepsOnlyItsBits() {
        assertKeeps(Rv32Csr.MSTATUS, -1, MSTATUS_BITS);
        assertKeeps(Rv32Csr.MIE, -1, INTERRUPT_BITS);
        assertKeeps(Rv32Csr.MTVEC, -1, 0xFFFFFFFD);
        assertKeeps(Rv32Csr.MTVEC, 0x2002, 0x2000);
        assertKeeps(Rv32Csr.MEPC, -1, 0xFFFFFFFE);
        assertKeeps(Rv32Csr.MCAUSE, 0x8000000B, 0x8000000B);
        assertKeeps(Rv32Csr.MTVAL, -1, -1);
        assertKeeps(Rv32Csr.MSCRATCH, -1, -1);
        assertKeeps(Rv32Csr.MCOUNTEREN, -1, 0b101);
        assertKeeps(Rv32Csr.MISA, 0, RV32IMAC_WITH_USER);
        assertKeeps(Rv32Csr.MIP, -1, 0);
        for (int address : List.of(Rv32Csr.MSTATUSH, Rv32Csr.MENVCFG, Rv32Csr.MENVCFGH, 0xB03, 0xB9F, 0x323)) {
            assertKeeps(address, -1, 0);
        }
    }

    private static void assertKeeps(int address, int written, int kept) {
        assertThat(new Rv32Bench().csr(address, written).readCsr(address)).as(Rv32Csr.name(address))
                .isEqualTo(kept);
    }

    @Test
    void aModeThatDoesNotExistLeavesTheOldOneInMpp() {
        Rv32Bench bench = new Rv32Bench().csr(Rv32Csr.MSTATUS, 0x1800);
        assertThat(bench.csr(Rv32Csr.MSTATUS, 0x0808).readCsr(Rv32Csr.MSTATUS)).isEqualTo(0x1808);
        assertThat(bench.csr(Rv32Csr.MSTATUS, 0x1000).readCsr(Rv32Csr.MSTATUS)).isEqualTo(0x1800);
        assertThat(bench.csr(Rv32Csr.MSTATUS, 0).readCsr(Rv32Csr.MSTATUS)).isZero();
    }

    @Test
    void thePinsAreSeenInMip() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.csrRead(A0, Rv32Csr.MIP), NOP);
        bench.inputs = new Rv32Inputs(true, false, true);
        bench.instruction();
        assertThat(bench.register(A0)).isEqualTo(0x808);
        bench.inputs = new Rv32Inputs(false, true, false);
        bench.instruction();
        assertThat(bench.readCsr(Rv32Csr.MIP)).isEqualTo(0x80);
    }

    @Test
    void aProgramInUserModeReachesNoMachineRegister() {
        for (int address : Rv32Csr.addresses()) {
            Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.csrRead(A0, address))
                    .mode(Rv32MachineState.Mode.USER);
            assertThat(isIllegal(bench)).as(Rv32Csr.name(address)).isTrue();
        }
    }

    @Test
    void theMachineSaysWhichCountersAUserProgramReads() {
        assertUserReads(Rv32Csr.CYCLE, 0b001);
        assertUserReads(Rv32Csr.CYCLEH, 0b001);
        assertUserReads(Rv32Csr.INSTRET, 0b100);
        assertUserReads(Rv32Csr.INSTRETH, 0b100);
    }

    private static void assertUserReads(int address, int enable) {
        for (int enabled = 0; enabled < 8; enabled++) {
            Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.csrRead(A0, address))
                    .csr(Rv32Csr.MCOUNTEREN, enabled).mode(Rv32MachineState.Mode.USER);
            assertThat(isIllegal(bench)).isEqualTo((enabled & enable) == 0);
        }
    }

    @Test
    void theClocksAndTheInstructionsAreCounted() {
        Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.lui(A1, 8), Rv32Assembler.lw(ZERO, 0, A1),
                Rv32Assembler.amoadd(ZERO, ZERO, A1), Rv32Assembler.jal(ZERO, 4),
                Rv32Assembler.csrRead(A0, Rv32Csr.CYCLE), Rv32Assembler.csrRead(A1, Rv32Csr.INSTRET));
        bench.instructions(6);
        assertThat(bench.register(A0)).isEqualTo(7);
        assertThat(bench.register(A1)).isEqualTo(5);
        assertThat(bench.readCsr(Rv32Csr.MCYCLE)).isEqualTo(9);
        assertThat(bench.readCsr(Rv32Csr.MINSTRET)).isEqualTo(6);
    }

    @Test
    void aWrittenCounterIsReadAsWrittenByTheNextInstruction() {
        for (int counter : List.of(Rv32Csr.MCYCLE, Rv32Csr.MINSTRET)) {
            Rv32Bench bench = new Rv32Bench().program(Rv32Assembler.csrWrite(counter, A1),
                    Rv32Assembler.csrRead(A0, counter), Rv32Assembler.csrRead(A0, counter + 0x80))
                    .register(A1, -1);
            bench.instructions(2);
            assertThat(bench.register(A0)).isEqualTo(-1);
            assertThat(bench.instruction()).isOne();
            assertThat(bench.register(A0)).isOne();
            assertThat(bench.csr(counter + 0x80, 5).readCsr(counter + 0x80)).isEqualTo(5);
        }
    }

    @Test
    void whatTrapsIsNotCountedAsAnInstruction() {
        for (int word : new int[] {Rv32Assembler.ECALL, Rv32Assembler.EBREAK, 0, Rv32Assembler.lw(A0, 1, ZERO)}) {
            Rv32Bench bench = new Rv32Bench().program(word).csr(Rv32Csr.MTVEC, 0x2000);
            int before = bench.readCsr(Rv32Csr.MINSTRET);
            bench.instruction();
            assertThat(bench.pc()).isEqualTo(0x2000);
            assertThat(bench.readCsr(Rv32Csr.MINSTRET)).isEqualTo(before);
        }
    }
}
