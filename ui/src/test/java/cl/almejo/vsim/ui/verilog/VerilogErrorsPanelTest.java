package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

class VerilogErrorsPanelTest {

    @BeforeEach
    void language() {
        Messages.initialize(Messages.SPANISH);
    }

    @Test
    void eachErrorIsFileLineDashText() {
        assertThat(VerilogErrorsPanel.line(new YosysMessage(Optional.of("a.v"), OptionalInt.of(5), "syntax error")))
                .isEqualTo("a.v:5 — syntax error");
        assertThat(VerilogErrorsPanel.line(new YosysMessage(Optional.of("a.v"), OptionalInt.empty(), "oops")))
                .isEqualTo("a.v — oops");
        assertThat(VerilogErrorsPanel.line(new YosysMessage(Optional.empty(), OptionalInt.empty(), "fallo general")))
                .isEqualTo("fallo general");
    }

    @Test
    void theListHasEveryErrorAndTheOutputIsFoldedUntilAsked() {
        VerilogErrorsPanel panel = new VerilogErrorsPanel(List.of(
                new YosysMessage(Optional.of("a.v"), OptionalInt.of(5), "uno"),
                new YosysMessage(Optional.of("b.sv"), OptionalInt.of(2), "dos")), "salida completa");

        assertThat(panel.listedText()).isEqualTo("a.v:5 — uno\nb.sv:2 — dos");
        assertThat(panel.outputShown()).isFalse();
        assertThat(panel.showOutputButton().getText()).isEqualTo("Ver salida de Yosys");

        panel.showOutputButton().doClick();

        assertThat(panel.outputShown()).isTrue();
    }
}
