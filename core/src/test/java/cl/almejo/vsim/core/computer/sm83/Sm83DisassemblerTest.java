package cl.almejo.vsim.core.computer.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The names the part shows for an instruction, with its operands in hexadecimal. */
class Sm83DisassemblerTest {

    private static final int NOT_READ = -1;

    private static String name(int opcode, int operand1, int operand2) {
        return Sm83Disassembler.name(opcode, false, operand1, operand2);
    }

    @Test
    void loadsNameTheirRegistersAndMemory() {
        assertThat(name(0x7E, 0, 0)).isEqualTo("LD A,(HL)");
        assertThat(name(0x41, 0, 0)).isEqualTo("LD B,C");
        assertThat(name(0x36, 0x12, 0)).isEqualTo("LD (HL),12");
        assertThat(name(0x21, 0x4D, 0x01)).isEqualTo("LD HL,014D");
        assertThat(name(0x22, 0, 0)).isEqualTo("LD (HL+),A");
        assertThat(name(0x3A, 0, 0)).isEqualTo("LD A,(HL-)");
        assertThat(name(0xEA, 0x00, 0xC0)).isEqualTo("LD (C000),A");
        assertThat(name(0x08, 0x10, 0xD0)).isEqualTo("LD (D010),SP");
        assertThat(name(0xE0, 0x40, 0)).isEqualTo("LDH (FF40),A");
        assertThat(name(0xF2, 0, 0)).isEqualTo("LDH A,(C)");
        assertThat(name(0xF8, 0xFE, 0)).isEqualTo("LD HL,SP-02");
        assertThat(name(0xF1, 0, 0)).isEqualTo("POP AF");
    }

    @Test
    void jumpsAndCallsNameTheirTargetAndCondition() {
        assertThat(name(0xC3, 0x50, 0x01)).isEqualTo("JP 0150");
        assertThat(name(0xCA, 0x50, 0x01)).isEqualTo("JP Z,0150");
        assertThat(name(0x18, 0xFE, 0)).isEqualTo("JR -02");
        assertThat(name(0x30, 0x05, 0)).isEqualTo("JR NC,+05");
        assertThat(name(0xCD, 0x00, 0x20)).isEqualTo("CALL 2000");
        assertThat(name(0xD8, 0, 0)).isEqualTo("RET C");
        assertThat(name(0xFF, 0, 0)).isEqualTo("RST 38");
        assertThat(name(0xE9, 0, 0)).isEqualTo("JP HL");
    }

    @Test
    void arithmeticAndControlHaveTheirUsualNames() {
        assertThat(name(0x80, 0, 0)).isEqualTo("ADD A,B");
        assertThat(name(0xFE, 0x10, 0)).isEqualTo("CP 10");
        assertThat(name(0x96, 0, 0)).isEqualTo("SUB (HL)");
        assertThat(name(0x09, 0, 0)).isEqualTo("ADD HL,BC");
        assertThat(name(0xE8, 0x02, 0)).isEqualTo("ADD SP,+02");
        assertThat(name(0x27, 0, 0)).isEqualTo("DAA");
        assertThat(name(0x76, 0, 0)).isEqualTo("HALT");
        assertThat(name(0x10, 0, 0)).isEqualTo("STOP");
        assertThat(name(0xFB, 0, 0)).isEqualTo("EI");
        assertThat(name(0x34, 0, 0)).isEqualTo("INC (HL)");
        assertThat(name(0x0B, 0, 0)).isEqualTo("DEC BC");
    }

    @Test
    void cbInstructionsNameTheirOperationBitAndTarget() {
        assertThat(Sm83Disassembler.name(0x46, true, 0, 0)).isEqualTo("BIT 0,(HL)");
        assertThat(Sm83Disassembler.name(0x37, true, 0, 0)).isEqualTo("SWAP A");
        assertThat(Sm83Disassembler.name(0xFF, true, 0, 0)).isEqualTo("SET 7,A");
        assertThat(Sm83Disassembler.name(0x88, true, 0, 0)).isEqualTo("RES 1,B");
        assertThat(Sm83Disassembler.name(0xCB, false, 0, 0)).isEqualTo("CB");
    }

    @Test
    void anOperandNotReadYetIsShownAsQuestionMarks() {
        assertThat(name(0xC3, NOT_READ, NOT_READ)).isEqualTo("JP ????");
        assertThat(name(0xC3, 0x50, NOT_READ)).isEqualTo("JP ??50");
        assertThat(name(0x06, NOT_READ, NOT_READ)).isEqualTo("LD B,??");
    }

    @Test
    void anIllegalOpcodeIsNamedAsADataByte() {
        assertThat(name(0xD3, 0, 0)).isEqualTo("DB D3");
    }

    @Test
    void everyOpcodeHasANameAndTheLegalOnesAreAllDifferent() {
        Set<String> names = new HashSet<>();
        for (int opcode = 0; opcode < Sm83Bench.OPCODES; opcode++) {
            names.add(name(opcode, 0x12, 0x34));
            assertThat(Sm83Disassembler.name(opcode, true, 0, 0)).isNotBlank();
        }
        assertThat(names).hasSize(Sm83Bench.OPCODES);
    }

    @Test
    void theStateNamesItsInstructionOrTheInterruptBeingServed() {
        Sm83Bench bench = new Sm83Bench().start(Sm83StartState.at(0xC000).sp(0xD000).ime(true))
                .load(0xC000, 0xC3, 0x50, 0x01);
        bench.cycle();
        assertThat(Sm83Disassembler.name(bench.state())).isEqualTo("JP ????");
        bench.cycle();
        bench.cycle();
        assertThat(Sm83Disassembler.name(bench.state())).isEqualTo("JP 0150");
        bench.cycle();
        bench.interruptsRequested = 1;
        bench.cycle();
        assertThat(Sm83Disassembler.name(bench.state())).isEqualTo("INT 40");
    }
}
