package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.logic.Minimization;
import cl.almejo.vsim.ui.i18n.Messages;
import net.miginfocom.swing.MigLayout;

import javax.swing.AbstractButton;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The step-4 option controls the Karnaugh panels share: the gate combo, the form radios and the «share terms» box,
 * each writing its change into the model's {@link WizardOptions} through the getter and setter it was given.
 */
final class OptionControls {

    private final Supplier<WizardOptions> options;
    private final Consumer<WizardOptions> setOptions;
    private final JPanel formsPanel = new JPanel(new MigLayout("insets 0"));
    private final GateStyleCombo gateCombo;
    private boolean showing;
    private final Map<Minimization.Form, JRadioButton> formButtons = new EnumMap<>(Minimization.Form.class);
    private final JCheckBox share;

    OptionControls(Supplier<WizardOptions> options, Consumer<WizardOptions> setOptions) {
        this(options, setOptions, true);
    }

    /** Only the form radios, for the panel that shows nothing else; there is no gate combo or box then. */
    static OptionControls formsOnly(Supplier<WizardOptions> options, Consumer<WizardOptions> setOptions) {
        return new OptionControls(options, setOptions, false);
    }

    private OptionControls(Supplier<WizardOptions> options, Consumer<WizardOptions> setOptions, boolean withGates) {
        this.options = options;
        this.setOptions = setOptions;
        ButtonGroup forms = new ButtonGroup();
        if (withGates) {
            gateCombo = new GateStyleCombo();
            gateCombo.addActionListener(event -> gateChosen());
            share = new JCheckBox(Messages.text("karnaugh.expression.share"));
            share.addActionListener(event -> setOptions.accept(options.get().withShareTerms(share.isSelected())));
        } else {
            gateCombo = null;
            share = null;
        }
        addForm(forms, Minimization.Form.SUM_OF_PRODUCTS, "karnaugh.expression.form.sop");
        addForm(forms, Minimization.Form.PRODUCT_OF_SUMS, "karnaugh.expression.form.pos");
    }

    private void gateChosen() {
        if (!showing) {
            setOptions.accept(options.get().withGates(WizardOptions.GateChoice.valueOf(gateCombo.chosen().name())));
        }
    }

    private void addForm(ButtonGroup group, Minimization.Form form, String key) {
        JRadioButton button = new JRadioButton(Messages.text(key));
        button.addActionListener(event -> setOptions.accept(options.get().withForm(form)));
        group.add(button);
        formsPanel.add(button);
        formButtons.put(form, button);
    }

    GateStyleCombo gateCombo() {
        return gateCombo;
    }

    JPanel formsPanel() {
        return formsPanel;
    }

    JCheckBox shareBox() {
        return share;
    }

    AbstractButton formButton(Minimization.Form form) {
        return formButtons.get(form);
    }

    /** Shows the given options: the radio of each chosen option selected and the box set. */
    void sync(WizardOptions shown) {
        showing = true;
        try {
            gateCombo.setSelectedItem(GeneratorOptions.GateStyle.valueOf(shown.gates().name()));
        } finally {
            showing = false;
        }
        formButtons.get(shown.form()).setSelected(true);
        share.setSelected(shown.shareTerms());
    }

    /** Only the form radios, to show the selected form (the practice row has no gates or box). */
    void syncForm(WizardOptions shown) {
        formButtons.get(shown.form()).setSelected(true);
    }

    /** The form radios, in order (so a panel can lay them out in its own row). */
    Collection<JRadioButton> formRadios() {
        return formButtons.values();
    }

    /** The gate combo and the form radios (not the box), to enable or disable together. */
    Collection<JComponent> radioButtons() {
        List<JComponent> radios = new ArrayList<>(List.of(gateCombo));
        radios.addAll(formButtons.values());
        return radios;
    }
}
