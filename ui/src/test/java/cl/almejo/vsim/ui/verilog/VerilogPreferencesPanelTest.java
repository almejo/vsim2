package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class VerilogPreferencesPanelTest {

    private final AppPreferences preferences = AppPreferences.inMemory();

    @BeforeEach
    void language() {
        Messages.initialize(Messages.SPANISH);
    }

    private VerilogPreferencesPanel panel() {
        YosysProbe probe = new YosysProbe(name -> Optional.<Path>empty(),
                new FakeYosysLauncher((command, directory) -> "Yosys 0.71\n"), Runnable::run, Runnable::run);
        return new VerilogPreferencesPanel(preferences, probe, Runnable::run, Runnable::run);
    }

    @Test
    void theFieldStartsWithTheSavedCommandAndTypingSavesItAtOnce() {
        preferences.setYosysCommand(Optional.of("docker run yosys"));
        VerilogPreferencesPanel panel = panel();

        assertThat(panel.commandPanel().text()).isEqualTo("docker run yosys");
        panel.commandPanel().field().setText("  yosys-nuevo ");

        assertThat(preferences.yosysCommand()).contains("yosys-nuevo");
        panel.commandPanel().field().setText("   ");
        assertThat(preferences.yosysCommand()).isEmpty();
    }

    @Test
    void theLevelFollowsTheRememberedOneAndChoosingItIsRemembered() {
        preferences.setVerilogLevel(VerilogLevel.BASIC_GATES);
        VerilogPreferencesPanel panel = panel();

        assertThat(panel.levelRow().gatesRadio().isSelected()).isTrue();
        panel.levelRow().blocksRadio().doClick();

        assertThat(preferences.verilogLevel()).isEqualTo(VerilogLevel.BLOCKS);
    }

    @Test
    void theSearchTextsNameVerilogYosysTheCommandAndTheDrawingLevels() {
        String all = String.join(" ", panel().searchTexts()).toLowerCase();

        assertThat(all).contains("verilog", "yosys", "comando", "dibujar como", "bloques", "compuertas básicas");
    }

    @Test
    void theTestButtonAnswersWithTheTypedCommand() {
        VerilogPreferencesPanel panel = panel();
        panel.commandPanel().field().setText("yosys-x");

        panel.commandPanel().testButton().doClick();

        assertThat(panel.commandPanel().resultLine().getText()).isEqualTo("Funciona: Yosys 0.71");
    }

    @Test
    void aLongVersionLineDoesNotWidenThePage() {
        String longVersion =
                "Yosys 0.71 (git sha1 b4c586fd3, Release, Clang "
                + "/workspace/YoWASP/yosys/wasi-sdk-33.0-x86_64-linux/bin/clang -O3)";
        YosysProbe probe = new YosysProbe(name -> Optional.<Path>empty(),
                new FakeYosysLauncher((command, directory) -> longVersion + "\n"), Runnable::run, Runnable::run);
        VerilogPreferencesPanel panel = new VerilogPreferencesPanel(preferences, probe, Runnable::run, Runnable::run);
        panel.commandPanel().field().setText("yosys-x");
        int before = panel.getPreferredSize().width;

        panel.commandPanel().testButton().doClick();

        assertThat(panel.commandPanel().resultLine().getText()).isEqualTo("Funciona: Yosys 0.71");
        assertThat(panel.commandPanel().resultLine().getToolTipText()).isEqualTo(longVersion);
        assertThat(panel.getPreferredSize().width).isEqualTo(before);
    }

    @Test
    void theCommandHintIsAsWideAsThePageLikeTheIntro() {
        VerilogPreferencesPanel panel = panel();
        panel.setSize(800, 500);
        layoutDeep(panel);

        assertThat(panel.commandPanel().hint().getWidth()).isEqualTo(panel.commandPanel().field().getWidth());
    }

    private static void layoutDeep(java.awt.Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof java.awt.Container inner) {
                layoutDeep(inner);
            }
        }
    }
}
