package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.core.io.verilog.YosysScripts;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class VerilogHelpTest {

    private static final int MAXIMUM_HELP_HEIGHT = 340;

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
    void eachLevelHasTwoCommandsBuiltFromTheScriptsOfTheImporterNotRetyped() {
        for (VerilogLevel level : VerilogLevel.values()) {
            List<String> texts = VerilogHelp.commands(level).stream().map(VerilogHelp.Command::text).toList();

            assertThat(texts).hasSize(2);
            assertThat(texts.get(0)).contains(YosysScripts.circuit(level, List.of("circuito.v"), "mi_modulo"));
            assertThat(texts.get(1)).contains(YosysScripts.circuit(level, List.of("circuito.sv"), "mi_modulo"));
        }
    }

    @Test
    void theSystemVerilogCommandReadsWithSlangAndTheVerilogOneDoesNot() {
        for (VerilogLevel level : VerilogLevel.values()) {
            List<VerilogHelp.Command> commands = VerilogHelp.commands(level);

            assertThat(commands.get(0).text()).doesNotContain("read_slang");
            assertThat(commands.get(1).text()).contains("read_slang --threads 1");
            commands.forEach(command -> assertThat(command.text()).startsWith("yowasp-yosys -p '").endsWith("'"));
        }
    }

    @Test
    void theCommandsNameTheirFileKind() {
        assertThat(VerilogHelp.commands(VerilogLevel.BLOCKS).stream().map(VerilogHelp.Command::label).toList())
                .containsExactly(".v", ".sv (SystemVerilog)");
    }

    @Test
    void oneChooserOfTheKindsOfFileAndOneCopyButtonThatCopiesTheChosenOne() {
        List<String> copied = new ArrayList<>();
        VerilogHelpPanel panel = new VerilogHelpPanel(copied::add, VerilogLevel.BASIC_GATES);
        JComboBox<?> chooser = combos(panel).getFirst();
        JButton copy = buttons(panel).stream().filter(button -> "Copiar".equals(button.getText())).findFirst()
                .orElseThrow();

        for (int index = 0; index < chooser.getItemCount(); index++) {
            chooser.setSelectedIndex(index);
            copy.doClick();
        }

        assertThat(combos(panel)).hasSize(1);
        assertThat(copied).containsExactlyElementsOf(VerilogHelp.commands(VerilogLevel.BASIC_GATES).stream()
                .map(VerilogHelp.Command::text).toList());
    }

    @Test
    void theCommandBreaksBetweenWordsNotInTheMiddleOfOneAndCopyKeepsItOnOneLine() {
        List<String> copied = new ArrayList<>();
        VerilogHelpPanel panel = new VerilogHelpPanel(copied::add, VerilogLevel.BLOCKS);

        JTextArea command = areas(panel).stream().filter(area -> area.getText().startsWith("yowasp-yosys"))
                .findFirst().orElseThrow();
        buttons(panel).stream().filter(button -> "Copiar".equals(button.getText())).findFirst().orElseThrow()
                .doClick();

        assertThat(command.getWrapStyleWord()).isTrue();
        assertThat(copied.getFirst()).doesNotContain("\n");
    }

    @Test
    void changingTheLevelKeepsTheKindOfFileAndChangesTheCommand() {
        List<String> copied = new ArrayList<>();
        VerilogHelpPanel panel = new VerilogHelpPanel(copied::add, VerilogLevel.BLOCKS);
        combos(panel).getFirst().setSelectedIndex(1);

        panel.showLevel(VerilogLevel.BASIC_GATES);
        buttons(panel).stream().filter(button -> "Copiar".equals(button.getText())).findFirst().orElseThrow()
                .doClick();

        assertThat(combos(panel).getFirst().getSelectedIndex()).isEqualTo(1);
        assertThat(copied).containsExactly(VerilogHelp.commands(VerilogLevel.BASIC_GATES).get(1).text());
    }

    private static void layoutDeep(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layoutDeep(inner);
            }
        }
    }

    private static VerilogHelpPanel laidOut() {
        VerilogHelpPanel panel = new VerilogHelpPanel(text -> { }, VerilogLevel.BLOCKS);
        panel.setSize(panel.getPreferredSize());
        layoutDeep(panel);
        return panel;
    }

    @Test
    void theCopyButtonKeepsTheSizeOfAnyOtherButtonAndSitsInTheBottomRightOfTheCommandBox() {
        VerilogHelpPanel panel = laidOut();
        JButton copy = buttons(panel).stream().filter(button -> "Copiar".equals(button.getText())).findFirst()
                .orElseThrow();
        JTextArea command = areas(panel).stream().filter(area -> area.getText().startsWith("yowasp-yosys"))
                .findFirst().orElseThrow();

        assertThat(copy.getWidth()).isEqualTo(copy.getPreferredSize().width);
        assertThat(copy.getHeight()).isEqualTo(copy.getPreferredSize().height);
        assertThat(copy.getParent()).isSameAs(command.getParent());
        assertThat(copy.getY()).isGreaterThanOrEqualTo(command.getY() + command.getHeight());
        assertThat(copy.getX() + copy.getWidth()).isGreaterThan(command.getParent().getWidth() / 2);
    }

    @Test
    void theChooserIsLabelledAndDoesNotStretchAcrossTheWindow() {
        VerilogHelpPanel panel = laidOut();
        JComboBox<?> chooser = combos(panel).getFirst();

        assertThat(chooser.getWidth()).isEqualTo(chooser.getPreferredSize().width);
        assertThat(chooser.getWidth()).isLessThan(panel.getWidth() / 2);
        assertThat(chooser.getAccessibleContext().getAccessibleName()).isEqualTo("Archivos:");
        assertThat(labels(panel)).contains("Archivos:");
    }

    @Test
    void theCommandBoxIsAsTallAsItsLinesNotAFixedHugeArea() {
        VerilogHelpPanel panel = laidOut();
        JTextArea command = areas(panel).stream().filter(area -> area.getText().startsWith("yowasp-yosys"))
                .findFirst().orElseThrow();
        int lineHeight = command.getFontMetrics(command.getFont()).getHeight();
        int lines = command.getHeight() / lineHeight;

        assertThat(lines).isBetween(2, 7);
        assertThat(command.getHeight()).isLessThanOrEqualTo(lines * lineHeight + 2 * lineHeight);
    }

    private static List<String> labels(Container container) {
        List<String> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof javax.swing.JLabel label) {
                found.add(label.getText());
            }
            if (child instanceof Container inner) {
                found.addAll(labels(inner));
            }
        }
        return found;
    }

    /** The help unfolds inside the window: it must leave room for the rest on a small screen (768 px high). */
    @Test
    void theHelpIsShortEnoughForASmallScreen() {
        VerilogHelpPanel panel = new VerilogHelpPanel(text -> { }, VerilogLevel.BLOCKS);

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

    private static List<JTextArea> areas(Container container) {
        List<JTextArea> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JTextArea area) {
                found.add(area);
            } else if (child instanceof Container inner) {
                found.addAll(areas(inner));
            }
        }
        return found;
    }
}
