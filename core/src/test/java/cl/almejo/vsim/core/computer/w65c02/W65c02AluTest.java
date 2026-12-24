package cl.almejo.vsim.core.computer.w65c02;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class W65c02AluTest {

    @Test
    void inBinaryCarryAndOverflowTellWhatDidNotFit() {
        assertThat(W65c02Alu.add(0x50, 0x50, false, false)).isEqualTo(new W65c02Alu.Result(0xA0, false, true));
        assertThat(W65c02Alu.add(0xFF, 0x01, false, false)).isEqualTo(new W65c02Alu.Result(0x00, true, false));
        assertThat(W65c02Alu.subtract(0x50, 0x60, true, false)).isEqualTo(new W65c02Alu.Result(0xF0, false, false));
    }

    @Test
    void inDecimalEveryPairOfTwoDigitNumbersAddsAndSubtractsLikeOnPaper() {
        for (int left = 0; left < 100; left++) {
            for (int right = 0; right < 100; right++) {
                W65c02Alu.Result sum = W65c02Alu.add(decimal(left), decimal(right), false, true);
                assertThat(sum.value()).isEqualTo(decimal((left + right) % 100));
                assertThat(sum.carry()).isEqualTo(left + right >= 100);
                W65c02Alu.Result difference = W65c02Alu.subtract(decimal(left), decimal(right), true, true);
                assertThat(difference.value()).isEqualTo(decimal((left - right + 100) % 100));
                assertThat(difference.carry()).isEqualTo(left >= right);
            }
        }
    }

    private static int decimal(int number) {
        return number / 10 << 4 | number % 10;
    }
}
