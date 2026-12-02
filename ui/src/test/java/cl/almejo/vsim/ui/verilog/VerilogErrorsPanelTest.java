package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.YosysMessage;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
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
    void theMessagesThatAreNotYosysWordsAreSaidInTheInterfaceLanguage() {
        assertThat(VerilogErrorsPanel.line(YosysMessage.exitCode(3))).isEqualTo("Yosys terminó con el código 3 sin decir nada.");
        assertThat(VerilogErrorsPanel.line(YosysMessage.noOutput())).isEqualTo("Yosys no escribió el resultado (out.json).");
        assertThat(VerilogErrorsPanel.line(YosysMessage.notANetlist()))
                .isEqualTo("Yosys escribió un out.json que no es un circuito.");
        Messages.initialize(Locale.ENGLISH);
        assertThat(VerilogErrorsPanel.line(YosysMessage.exitCode(3))).isEqualTo("Yosys ended with code 3 and said nothing.");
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
