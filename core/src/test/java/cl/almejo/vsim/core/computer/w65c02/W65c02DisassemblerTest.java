package cl.almejo.vsim.core.computer.w65c02;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class W65c02DisassemblerTest {

    private static final int NOT_READ = W65c02State.Operands.NOT_READ;

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"EA|NOP", "0A|ASL A", "A9|LDA #$10", "A5|LDA $10", "B5|LDA $10,X",
        "B6|LDX $10,Y", "B2|LDA ($10)", "A1|LDA ($10,X)", "B1|LDA ($10),Y", "8D|STA $6010", "9D|STA $6010,X",
        "99|STA $6010,Y", "6C|JMP ($6010)", "7C|JMP ($6010,X)", "D0|BNE $8012", "3F|BBR3 $10,$8063",
        "F7|SMB7 $10", "5C|NOP ($5C)"})
    void everyModeReadsAsInAnAssembler(String code, String text) {
        assertThat(W65c02Disassembler.text(0x8000, Integer.parseInt(code, 16), 0x10, 0x60)).isEqualTo(text);
    }

    @Test
    void aBranchBackwardsShowsWhereItGoes() {
        assertThat(W65c02Disassembler.text(0x8000, 0x80, 0xFE, NOT_READ)).isEqualTo("BRA $8000");
    }

    @Test
    void aByteNotReadYetIsAQuestionMark() {
        W65c02Bench bench = W65c02Bench.running(0x8D, 0x10, 0x60);
        bench.cycles(1);
        assertThat(W65c02Disassembler.text(bench.core.state())).isEqualTo("STA $????");
        bench.cycles(1);
        assertThat(W65c02Disassembler.text(bench.core.state())).isEqualTo("STA $??10");
        bench.cycles(1);
        assertThat(W65c02Disassembler.text(bench.core.state())).isEqualTo("STA $6010");
    }

    @Test
    void theResetIsNoInstruction() {
        assertThat(W65c02Disassembler.text(new W65c02Core().state())).isEmpty();
    }
}
