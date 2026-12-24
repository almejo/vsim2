package cl.almejo.vsim.core.computer.w65c02;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class W65c02OpcodeTest {

    @Test
    void theChipHas212OpcodesOf70InstructionsAndKeeps44ForLater() {
        assertThat(IntStream.range(0, 256).filter(code -> W65c02Opcode.of(code).isReserved()).count()).isEqualTo(44);
        assertThat(IntStream.range(0, 256).mapToObj(code -> W65c02Opcode.of(code).operation())
                .filter(operation -> operation != W65c02Operation.RESERVED).distinct().count()).isEqualTo(70);
    }

    @ParameterizedTest
    @CsvSource({"02,2,2", "03,1,1", "44,2,3", "54,2,4", "5C,3,8", "DC,3,4", "FC,3,4", "FB,1,1"})
    void aReservedOpcodeKeepsItsOwnLengthAndCycles(String code, int bytes, int cycles) {
        W65c02Bench bench = W65c02Bench.running(Integer.parseInt(code, 16));

        assertThat(bench.instruction()).isEqualTo(cycles);
        assertThat(bench.registers().pc()).isEqualTo(W65c02Bench.PROGRAM + bytes);
        assertThat(bench.core.state().reservedAddress()).isEqualTo(W65c02Bench.PROGRAM);
        assertThat(bench.core.state().mode()).isEqualTo(W65c02State.Mode.RUNNING);
    }
}
