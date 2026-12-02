package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.core.io.verilog.YosysScripts;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComboBox;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VerilogHelpTest {

    private static final int MAXIMUM_HELP_HEIGHT = 480;

    @BeforeEach
    void language() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<JButton> buttons(Container container) {
        List<JButton> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JButton button) {
                found.add(button);
            }
            if (child instanceof Container inner) {
                found.addAll(buttons(inner));
            }
        }
        return found;
    }

    @Test
    void thereAreFourCommandsBuiltFromTheScriptsOfTheImporterNotRetyped() {
        List<String> texts = VerilogHelp.commands().stream().map(VerilogHelp.Command::text).toList();

        assertThat(texts).hasSize(4);
        for (VerilogLevel level : VerilogLevel.values()) {
            assertThat(texts).anyMatch(text -> text.contains(
                    YosysScripts.circuit(level, List.of("circuito.v"), "mi_modulo")));
            assertThat(texts).anyMatch(text -> text.contains(
                    YosysScripts.circuit(level, List.of("circuito.sv"), "mi_modulo")));
        }
    }

    @Test
    void theSystemVerilogCommandsReadWithSlangAndTheVerilogOnesDoNot() {
        for (VerilogHelp.Command command : VerilogHelp.commands()) {
            boolean systemVerilog = command.text().contains("circuito.sv");
            assertThat(command.text().contains("read_slang --threads 1")).isEqualTo(systemVerilog);
            assertThat(command.text()).startsWith("yowasp-yosys -p '").endsWith("'");
        }
    }

    @Test
    void theCommandsNameTheirLevelAndFileKind() {
        assertThat(VerilogHelp.commands().stream().map(VerilogHelp.Command::label).toList())
                .anyMatch(label -> label.contains("Bloques") && label.contains(".v") && !label.contains(".sv"))
                .anyMatch(label -> label.contains("Bloques") && label.contains(".sv"))
                .anyMatch(label -> label.contains("Compuertas") && label.contains(".v") && !label.contains(".sv"))
                .anyMatch(label -> label.contains("Compuertas") && label.contains(".sv"));
    }

    @Test
    void oneChooserOfTheFourCommandsAndOneCopyButtonThatCopiesTheChosenOne() {
        List<String> copied = new ArrayList<>();
        VerilogHelpPanel panel = new VerilogHelpPanel(copied::add);
        JComboBox<?> chooser = combos(panel).getFirst();
        List<JButton> copyButtons = buttons(panel).stream().filter(button -> "Copiar".equals(button.getText()))
                .toList();

        for (int index = 0; index < chooser.getItemCount(); index++) {
            chooser.setSelectedIndex(index);
            copyButtons.getFirst().doClick();
        }

        assertThat(combos(panel)).hasSize(1);
        assertThat(copyButtons).hasSize(1);
        assertThat(copied).containsExactlyElementsOf(VerilogHelp.commands().stream().map(VerilogHelp.Command::text)
                .toList());
    }

    @Test
    void theShownCommandFollowsTheChooser() {
        VerilogHelpPanel panel = new VerilogHelpPanel(text -> { });
        JComboBox<?> chooser = combos(panel).getFirst();

        chooser.setSelectedIndex(chooser.getItemCount() - 1);

        assertThat(allText(panel)).contains(VerilogHelp.commands().getLast().text())
                .doesNotContain(VerilogHelp.commands().getFirst().text());
    }

    /** The chooser's accessory must leave the file list and «Abrir» on a small screen (768 px high). */
    @Test
    void theHelpIsShortEnoughForASmallScreen() {
        VerilogHelpPanel panel = new VerilogHelpPanel(text -> { });

        assertThat(panel.getPreferredSize().height).isLessThanOrEqualTo(MAXIMUM_HELP_HEIGHT);
    }

    private static List<JComboBox<?>> combos(Container container) {
        List<JComboBox<?>> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JComboBox<?> combo) {
                found.add(combo);
            } else if (child instanceof Container inner) {
                found.addAll(combos(inner));
            }
        }
        return found;
    }

    @Test
    void theHelpSaysHowToInstallYosys() {
        VerilogHelpPanel panel = new VerilogHelpPanel(text -> { });

        assertThat(allText(panel)).contains("pipx install yowasp-yosys").contains("OSS CAD Suite");
    }

    private static String allText(Container container) {
        StringBuilder text = new StringBuilder();
        for (Component child : container.getComponents()) {
            if (child instanceof javax.swing.text.JTextComponent field) {
                text.append(field.getText()).append('\n');
            } else if (child instanceof javax.swing.JLabel label) {
                text.append(label.getText()).append('\n');
            }
            if (child instanceof Container inner) {
                text.append(allText(inner));
            }
        }
        return text.toString();
    }
}
