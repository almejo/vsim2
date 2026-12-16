package cl.almejo.vsim.core.logic;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BitTest {

    @Test
    void trueIsOneAndFalseIsZero() {
        assertThat(Bit.number(true)).isEqualTo(1);
        assertThat(Bit.number(false)).isZero();
        assertThat(Bit.text(true)).isEqualTo("1");
        assertThat(Bit.text(false)).isEqualTo("0");
    }
}
