package cl.almejo.vsim.ui.verilog;

import cl.almejo.vsim.core.io.verilog.VerilogLevel;
import cl.almejo.vsim.ui.app.AppPreferences;
import cl.almejo.vsim.ui.i18n.Messages;
import com.formdev.flatlaf.util.UIScale;
import net.miginfocom.swing.MigLayout;

import javax.swing.ButtonGroup;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import java.util.List;
import java.util.function.Consumer;

/**
 * «Dibujar como: ( ) Bloques ( ) Compuertas básicas», bound to the level the Verilog import remembers: the import
 * window and Preferencias both show it, so one place builds it.
 */
final class VerilogLevelRow extends JPanel {

    static final String BLOCKS_NAME = "verilog.blocks";
    static final String GATES_NAME = "verilog.gates";

    /** Unscaled pixels at 100 %: the gap between the label and the options. */
    private static final int GAP = 12;

    private final JRadioButton blocks = new JRadioButton(Messages.text(VerilogImportTexts.WINDOW_BLOCKS));
    private final JRadioButton gates = new JRadioButton(Messages.text(VerilogImportTexts.WINDOW_GATES));
    private final JLabel label = new JLabel(Messages.text(VerilogImportTexts.WINDOW_LEVEL));

    /** {@code chosen} is told the level after the user picks one and it is remembered. */
    VerilogLevelRow(AppPreferences preferences, Consumer<VerilogLevel> chosen) {
        super(new MigLayout("insets 0, gapx " + UIScale.scale(GAP)));
        ButtonGroup group = new ButtonGroup();
        group.add(blocks);
        group.add(gates);
        blocks.setName(BLOCKS_NAME);
        gates.setName(GATES_NAME);
        VerilogLevel level = preferences.verilogLevel();
        blocks.setSelected(level == VerilogLevel.BLOCKS);
        gates.setSelected(level == VerilogLevel.BASIC_GATES);
        blocks.addActionListener(action -> choose(preferences, VerilogLevel.BLOCKS, chosen));
        gates.addActionListener(action -> choose(preferences, VerilogLevel.BASIC_GATES, chosen));
        add(label);
        add(blocks);
        add(gates);
    }

    private static void choose(AppPreferences preferences, VerilogLevel level, Consumer<VerilogLevel> chosen) {
        preferences.setVerilogLevel(level);
        chosen.accept(level);
    }

    JRadioButton blocksRadio() {
        return blocks;
    }

    JRadioButton gatesRadio() {
        return gates;
    }

    /** The texts the preferences search looks at. */
    List<String> searchTexts() {
        return List.of(label.getText(), blocks.getText(), gates.getText());
    }
}
