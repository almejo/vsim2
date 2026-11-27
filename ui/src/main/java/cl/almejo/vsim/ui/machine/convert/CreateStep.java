package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.machine.convert.ConversionCost;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import cl.almejo.vsim.ui.panels.TextChanges;
import cl.almejo.vsim.ui.panels.TextRenderers;
import cl.almejo.vsim.ui.theme.ReadableColors;
import net.miginfocom.swing.MigLayout;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Step 5 «Crear»: the new component's name, its flip-flops (D, JK or T) and gates (AND / OR / NOT, only NAND, only
 * NOR), the code of step 2, what will be made (flip-flops with CLR = RST, gates, the machine's pins), where it goes,
 * and VSim's check that the circuit does what the machine does («✓ … con RST y al encender»). «Crear» is the
 * assistant's button.
 */
final class CreateStep extends JPanel {

    private final ConversionAssistantModel model;
    private final JTextField name = new JTextField(24);
    private final JComboBox<FlipFlopKind> flipFlops = new JComboBox<>(FlipFlopKind.values());
    private final JComboBox<GeneratorOptions.GateStyle> gates = new JComboBox<>(GeneratorOptions.GateStyle.values());
    private final JLabel code = new JLabel();
    private final JPanel created = new JPanel(new MigLayout("insets 0, fillx, wrap 1", "[grow, fill]"));
    private final JTextArea nameProblem = errorParagraph();
    private final JTextArea check = Paragraphs.of("", Font.BOLD);
    private final List<String> createdLines = new ArrayList<>();
    private boolean updating;

    CreateStep(ConversionAssistantModel model) {
        super(new MigLayout("insets 12, fillx, wrap 1, hidemode 3", "[grow, fill]"));
        this.model = model;
        name.setText(model.name());
        TextChanges.onChange(name, this::nameTyped);
        flipFlops.setRenderer(TextRenderers.of(FlipFlopKind.class,
                (kind, index) -> ConversionTexts.flipFlopName(kind)));
        gates.setRenderer(TextRenderers.of(GeneratorOptions.GateStyle.class,
                (style, index) -> ConversionTexts.gatesName(style)));
        flipFlops.addActionListener(event -> chosen());
        gates.addActionListener(event -> chosen());

        JPanel form = new JPanel(new MigLayout("insets 0", "[right][grow, fill]"));
        form.add(label("machine.convert.create.name", name));
        form.add(name, "wrap");
        form.add(new JLabel(""));
        form.add(nameProblem, "wmin 100, wrap");
        form.add(label("machine.convert.create.flipFlops", flipFlops));
        form.add(flipFlops, "growx 0, wrap");
        form.add(label("machine.convert.create.gates", gates));
        form.add(gates, "growx 0, wrap");
        form.add(new JLabel(Messages.text("machine.convert.create.code")));
        form.add(code, "wrap");
        add(form);
        add(Paragraphs.of(Messages.text("machine.convert.create.whatTitle"), Font.BOLD), "gaptop 12, wmin 100");
        add(created, "wmin 100");
        add(Paragraphs.of(Messages.text("machine.convert.create.help")), "gaptop 12, wmin 100");
        add(check, "gaptop 8, wmin 100");
        add(Paragraphs.of(Messages.text("machine.convert.create.after")), "gaptop 8, wmin 100");
        refresh();
    }

    private static JLabel label(String key, Component labelled) {
        JLabel label = new JLabel(Messages.text(key));
        label.setLabelFor(labelled);
        return label;
    }

    private static JTextArea errorParagraph() {
        return Paragraphs.colored("", ReadableColors::errorText);
    }

    private void nameTyped() {
        if (!updating) {
            model.setName(name.getText());
        }
    }

    private void chosen() {
        if (updating) {
            return;
        }
        model.chooseFlipFlops((FlipFlopKind) flipFlops.getSelectedItem());
        model.chooseGates((GeneratorOptions.GateStyle) gates.getSelectedItem());
    }

    void refresh() {
        updating = true;
        try {
            flipFlops.setSelectedItem(model.options().flipFlops());
            gates.setSelectedItem(model.options().gates().gates());
        } finally {
            updating = false;
        }
        code.setText(ConversionTexts.encodingName(model.options().encoding()));
        Optional<String> problem = model.nameProblem();
        nameProblem.setText(problem.orElse(""));
        nameProblem.setVisible(problem.isPresent());
        refreshCreated();
        check.setText(currentCheck());
    }

    private void refreshCreated() {
        created.removeAll();
        createdLines.clear();
        model.preview().filter(preview -> !model.working()).ifPresent(preview -> {
            ConversionCost cost = preview.costs().get(preview.options().encoding());
            createdLines.addAll(ConversionTexts.whatIsCreated(preview.plan(), cost, model.machine()));
        });
        createdLines.forEach(line -> created.add(Paragraphs.of("• " + line), "wmin 100"));
        created.revalidate();
    }

    private String currentCheck() {
        if (model.failed()) {
            return Messages.text("machine.convert.check.error");
        }
        if (model.working()) {
            return Messages.text("machine.convert.check.working");
        }
        return model.preview().flatMap(ConversionAssistantModel.Preview::check)
                .map(found -> ConversionTexts.check(found, model.machine()))
                .orElse("");
    }

    JTextField nameField() {
        return name;
    }

    JComboBox<FlipFlopKind> flipFlopChoice() {
        return flipFlops;
    }

    JComboBox<GeneratorOptions.GateStyle> gatesChoice() {
        return gates;
    }

    List<String> createdLines() {
        return List.copyOf(createdLines);
    }

    String checkText() {
        return check.getText();
    }
}
