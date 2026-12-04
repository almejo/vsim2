package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.panels.TextRenderers;

import javax.swing.JComboBox;
import java.util.Arrays;
import java.util.List;

/**
 * The gate family choice («AND / OR / NOT», «Solo NAND», «Solo NOR») as one combo: the Karnaugh assistant's three
 * panels and the state machine's «Convertir a circuito» step 5 all offer it, with these options in this order.
 */
public final class GateStyleCombo extends JComboBox<GeneratorOptions.GateStyle> {

    public GateStyleCombo() {
        super(GeneratorOptions.GateStyle.values());
        setRenderer(TextRenderers.of(GeneratorOptions.GateStyle.class, (style, index) -> name(style)));
    }

    /** The text of a gate family, from the one set of bundle keys. */
    public static String name(GeneratorOptions.GateStyle style) {
        return Messages.text(switch (style) {
            case AND_OR_NOT -> "karnaugh.expression.gates.andOrNot";
            case NAND_ONLY -> "karnaugh.expression.gates.nandOnly";
            case NOR_ONLY -> "karnaugh.expression.gates.norOnly";
        });
    }

    /** The label that goes before the combo. */
    public static String labelText() {
        return Messages.text("karnaugh.expression.gates");
    }

    /** The texts of the options, in the order they are shown. */
    public List<String> optionTexts() {
        return Arrays.stream(GeneratorOptions.GateStyle.values()).map(GateStyleCombo::name).toList();
    }

    /** The chosen gate family. */
    public GeneratorOptions.GateStyle chosen() {
        return (GeneratorOptions.GateStyle) getSelectedItem();
    }
}
