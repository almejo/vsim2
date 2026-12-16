package cl.almejo.vsim.automation.edit;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PreparedEditTest {

    @Test
    void aPreparedEditWithoutItsCircuitSaysSo() {
        assertThatThrownBy(() -> new PreparedEdit(null, Optional.empty(), null, null, null, null, Optional.empty()))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("circuit");
    }
}
