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
        assertThat(panel.showOutputButton().getText()).isEqualTo("▸ Ver salida de Yosys");
        int foldedHeight = panel.getPreferredSize().height;

        panel.showOutputButton().doClick();

        assertThat(panel.outputShown()).isTrue();
        assertThat(panel.showOutputButton().getText()).isEqualTo("▾ Ver salida de Yosys");
        assertThat(panel.getPreferredSize().height).isGreaterThan(foldedHeight);
        panel.showOutputButton().doClick();
        assertThat(panel.outputShown()).isFalse();
        assertThat(panel.getPreferredSize().height).isEqualTo(foldedHeight);
    }

    @Test
    void oneErrorTakesLittleRoomAndAManyErrorsListStopsGrowingAtSixRows() {
        YosysMessage one = new YosysMessage(Optional.of("a.v"), OptionalInt.of(5), "syntax error");
        int oneHeight = new VerilogErrorsPanel(List.of(one), "log").getPreferredSize().height;
        List<YosysMessage> twenty = java.util.Collections.nCopies(20, one);
        int twentyHeight = new VerilogErrorsPanel(twenty, "log").getPreferredSize().height;

        assertThat(oneHeight).isLessThan(150);
        assertThat(twentyHeight).isLessThan(oneHeight * 4);
        assertThat(twentyHeight).isGreaterThan(oneHeight);
    }

    @Test
    void theEnglishFoldReadsAsAnAction() {
        Messages.initialize(Locale.ENGLISH);
        assertThat(new VerilogErrorsPanel(List.of(YosysMessage.noOutput()), "").showOutputButton().getText())
                .isEqualTo("▸ View Yosys output");
    }

    @Test
    void aMissingModuleIsSaidAsAFriendlyRowInBothLanguages() {
        YosysMessage placed = YosysMessage.missingModule(Optional.of("factorial.sv"), OptionalInt.of(17),
                "serial_multiplier");
        YosysMessage unplaced = YosysMessage.missingModule(Optional.empty(), OptionalInt.empty(), "serial_multiplier");

        assertThat(VerilogErrorsPanel.line(placed)).isEqualTo("factorial.sv:17 — usa el módulo serial_multiplier, que "
                + "no está en los archivos elegidos. Elige también el archivo que lo define.");
        assertThat(VerilogErrorsPanel.line(unplaced)).contains("serial_multiplier").contains("Elige también");
        Messages.initialize(Locale.ENGLISH);
        assertThat(VerilogErrorsPanel.line(placed)).startsWith("factorial.sv:17 — uses the module serial_multiplier")
                .contains("Choose the file that defines it too");
    }

    @Test
    void aCrashIsOneFriendlyRowThatMentionsTheTestbench() {
        assertThat(VerilogErrorsPanel.line(YosysMessage.crashed())).isEqualTo("Yosys se cayó leyendo los archivos. "
                + "Si elegiste un testbench (un módulo sin entradas ni salidas que solo prueba el circuito), quítalo "
                + "y vuelve a importar.");
        Messages.initialize(Locale.ENGLISH);
        assertThat(VerilogErrorsPanel.line(YosysMessage.crashed())).startsWith("Yosys crashed while reading the files.")
                .contains("testbench");
    }

    @Test
    void aFailureWithoutAnErrorLineSaysItsCodeAndPointsToTheOutputNotToATestbench() {
        assertThat(VerilogErrorsPanel.line(YosysMessage.failed(125)))
                .isEqualTo("Yosys terminó con un error (código 125) y no dijo cuál. "
                        + "Mira lo que escribió con «Ver salida de Yosys».")
                .doesNotContain("testbench");
        Messages.initialize(Locale.ENGLISH);
        assertThat(VerilogErrorsPanel.line(YosysMessage.failed(125))).contains("code 125").contains("View Yosys output")
                .doesNotContain("testbench");
    }

    @Test
    void theUnfoldedOutputIsAsTallAsItsLinesUpToACapThenScrolls() {
        String four = "uno\ndos\ntres\ncuatro";
        VerilogErrorsPanel shortLog = new VerilogErrorsPanel(List.of(YosysMessage.noOutput()), four);
        VerilogErrorsPanel longLog = new VerilogErrorsPanel(List.of(YosysMessage.noOutput()),
                String.join("\n", java.util.Collections.nCopies(200, "linea")));
        int folded = shortLog.getPreferredSize().height;
        shortLog.showOutputButton().doClick();
        longLog.showOutputButton().doClick();
        int fourLinesHeight = shortLog.getPreferredSize().height - folded;
        int lineHeight = shortLog.getFontMetrics(shortLog.getFont()).getHeight();

        assertThat(fourLinesHeight).isLessThan(8 * lineHeight);
        assertThat(longLog.getPreferredSize().height).isGreaterThan(shortLog.getPreferredSize().height);
        assertThat(longLog.getPreferredSize().height - folded).isLessThan(20 * lineHeight);
    }

    @Test
    void whenTheOnlyRowIsACrashTheIntroDoesNotTalkOfErrorsInTheVerilog() {
        VerilogErrorsPanel crash = new VerilogErrorsPanel(List.of(YosysMessage.crashed()), "log");
        VerilogErrorsPanel error = new VerilogErrorsPanel(List.of(YosysMessage.noOutput()), "log");

        assertThat(crash.introText()).isEqualTo("Yosys no pudo terminar de leer los archivos. No se importó nada.");
        assertThat(error.introText()).startsWith("Yosys encontró un error en el Verilog");
        Messages.initialize(Locale.ENGLISH);
        assertThat(new VerilogErrorsPanel(List.of(YosysMessage.crashed()), "log").introText())
                .isEqualTo("Yosys could not finish reading the files. Nothing was imported.");
    }
}
