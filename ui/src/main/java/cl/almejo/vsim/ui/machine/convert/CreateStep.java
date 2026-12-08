package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.machine.convert.ConversionCheck;
import cl.almejo.vsim.core.machine.convert.ConversionCost;
import cl.almejo.vsim.core.machine.convert.FlipFlopKind;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.GateStyleCombo;
import cl.almejo.vsim.ui.karnaugh.NameChips;
import cl.almejo.vsim.ui.karnaugh.Paragraphs;
import cl.almejo.vsim.ui.karnaugh.SoftPanel;
import cl.almejo.vsim.ui.panels.TextChanges;
import cl.almejo.vsim.ui.panels.TextRenderers;
import cl.almejo.vsim.ui.theme.ReadableColors;
import net.miginfocom.swing.MigLayout;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Step 5 «Crear», top-aligned and no wider than {@link #MAXIMUM_WIDTH}: a small form (the new component's name, its
 * flip-flops D, JK or T, its gates AND / OR / NOT, only NAND or only NOR, and the code of step 2, the labels in one
 * right-aligned column), a soft summary of what will be made (flip-flops with CLR = RST, gates, the machine's pins as
 * chips), VSim's check that the circuit does what the machine does as a banner (green with ✓ when it does, red with
 * where it differs when it does not) and what «Crear» does. «Crear» is the assistant's button.
 */
final class CreateStep extends JPanel {

    /** The content's widest, so it does not stretch across a maximised dialog. */
    static final int MAXIMUM_WIDTH = 720;

    /** What the check says, which picks its banner. */
    enum Verdict {
        /** Nothing to say (no circuit could be made for these options; step 2 says why). */
        NONE,
        /** VSim is still making and checking the circuit. */
        WORKING,
        /** The circuit does what the machine does. */
        PASSED,
        /** The circuit differs from the machine, or it could not be made: a VSim bug, always shown. */
        FAILED
    }

    private final ConversionAssistantModel model;
    private final JTextField name = new JTextField(24);
    private final JComboBox<FlipFlopKind> flipFlops = new JComboBox<>(FlipFlopKind.values());
    private final GateStyleCombo gates = new GateStyleCombo();
    private final JLabel code = new JLabel();
    private final List<JLabel> formLabels = new ArrayList<>();
    private final JPanel content = new JPanel(new MigLayout("insets 0, fillx, wrap 1, hidemode 3", "[grow, fill]"));
    private final JPanel created = new JPanel(new MigLayout("insets 0, fillx, wrap 1, gap 0 4", "[grow, fill]"));
    private final NameChips pins;
    private final JTextArea nameProblem = Paragraphs.colored("", ReadableColors::errorText);
    private final SoftPanel banner = new SoftPanel(new MigLayout("insets 8 12 8 12, fillx", "[grow, fill]"),
            SoftPanel.Tone.HINT);
    private final JTextArea check = Paragraphs.of("");
    private final JTextArea help = Paragraphs.of(Messages.text("machine.convert.create.help"));
    private final JTextArea after = Paragraphs.of(Messages.text("machine.convert.create.after"));
    private final JTextArea tests = Paragraphs.of(Messages.text("machine.convert.create.tests"));
    private final List<String> createdLines = new ArrayList<>();
    private Verdict verdict = Verdict.NONE;
    private boolean updating;

    CreateStep(ConversionAssistantModel model) {
        super(new MigLayout("insets 16 20 16 20, fillx, wrap 1", "[grow, left]"));
        this.model = model;
        this.pins = new NameChips(ConversionTexts.pins(model.machine()));
        name.setText(model.name());
        TextChanges.onChange(name, this::nameTyped);
        flipFlops.setRenderer(TextRenderers.of(FlipFlopKind.class,
                (kind, index) -> ConversionTexts.flipFlopName(kind)));
        flipFlops.addActionListener(event -> chosen());
        gates.addActionListener(event -> chosen());

        content.setOpaque(false);
        content.add(form(), "growx 0");
        content.add(summary(), "gaptop 16, " + Paragraphs.WRAP);
        banner.add(check, Paragraphs.WRAP);
        content.add(banner, "gaptop 12, " + Paragraphs.WRAP);
        content.add(help, "gaptop 14, " + Paragraphs.WRAP);
        content.add(after, "gaptop 4, " + Paragraphs.WRAP);
        tests.setVisible(model.machine().tests().stream().anyMatch(test -> test.compareWith().isEmpty()));
        content.add(tests, "gaptop 4, " + Paragraphs.WRAP);
        add(content, "growx, " + Paragraphs.WRAP + ", wmax " + MAXIMUM_WIDTH);
        refresh();
    }

    /** Nombre, Flip-flops, Compuertas and Código, their labels right-aligned in one column. */
    private JPanel form() {
        JPanel form = new JPanel(new MigLayout("insets 0, gap 10 6, hidemode 3", "[fill][left]"));
        form.setOpaque(false);
        form.add(label("machine.convert.create.name", name));
        form.add(name, "wrap");
        form.add(nameProblem, "skip 1, growx, " + Paragraphs.WRAP + ", wrap");
        form.add(label("machine.convert.create.flipFlops", flipFlops));
        form.add(flipFlops, "wrap");
        form.add(label("karnaugh.expression.gates", gates));
        form.add(gates, "wrap");
        form.add(label("machine.convert.create.code", code));
        form.add(code);
        return form;
    }

    /** «Lo que se va a crear»: the flip-flops and gates, then the pins as chips, on a soft panel. */
    private SoftPanel summary() {
        SoftPanel summary = new SoftPanel(new MigLayout("insets 10 14 10 14, fillx, wrap 1", "[grow, fill]"),
                SoftPanel.Tone.PLAIN);
        JLabel title = new JLabel(Messages.text("machine.convert.create.whatTitle"));
        title.setFont(title.getFont().deriveFont(Font.BOLD));
        summary.add(title);
        created.setOpaque(false);
        summary.add(created, "gaptop 4, " + Paragraphs.WRAP);
        JPanel pinsRow = new JPanel(new MigLayout("insets 0, gap 8", "[][]", "[center]"));
        pinsRow.setOpaque(false);
        pinsRow.add(new JLabel(Messages.text("machine.convert.create.pins")));
        pinsRow.add(pins);
        summary.add(pinsRow, "gaptop 4");
        return summary;
    }

    private JLabel label(String key, Component labelled) {
        JLabel label = new JLabel(Messages.text(key), SwingConstants.RIGHT);
        label.setLabelFor(labelled);
        formLabels.add(label);
        return label;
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
        model.chooseGates(gates.chosen());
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
        refreshCheck();
    }

    private void refreshCreated() {
        created.removeAll();
        createdLines.clear();
        model.preview().filter(preview -> !model.working()).ifPresent(preview -> {
            ConversionCost cost = preview.costs().get(preview.options().encoding());
            createdLines.addAll(ConversionTexts.whatIsCreated(preview.plan(), cost, model.machine()));
        });
        createdLines.forEach(line -> created.add(Paragraphs.of(line), Paragraphs.WRAP));
        created.revalidate();
    }

    private void refreshCheck() {
        Optional<ConversionCheck> found = model.preview().flatMap(ConversionAssistantModel.Preview::check);
        verdict = verdict(model.failed(), model.working(), found);
        check.setText(switch (verdict) {
            case NONE -> "";
            case WORKING -> Messages.text("machine.convert.check.working");
            case PASSED, FAILED -> model.failed() ? Messages.text("machine.convert.check.error")
                    : ConversionTexts.check(found.orElseThrow(), model.machine());
        });
        banner.setTone(switch (verdict) {
            case NONE, WORKING -> SoftPanel.Tone.HINT;
            case PASSED -> SoftPanel.Tone.SUCCESS;
            case FAILED -> SoftPanel.Tone.FAILURE;
        });
        banner.setVisible(verdict != Verdict.NONE);
        content.revalidate();
    }

    /**
     * What the check says: failed when making the circuit failed or the circuit differs, working while VSim is at it
     * (with the options it is working on), passed when the circuit does what the machine does.
     */
    static Verdict verdict(boolean failed, boolean working, Optional<ConversionCheck> found) {
        if (failed) {
            return Verdict.FAILED;
        }
        if (working) {
            return Verdict.WORKING;
        }
        return found.map(check -> check.passed() ? Verdict.PASSED : Verdict.FAILED).orElse(Verdict.NONE);
    }

    JTextField nameField() {
        return name;
    }

    JComboBox<FlipFlopKind> flipFlopChoice() {
        return flipFlops;
    }

    GateStyleCombo gatesChoice() {
        return gates;
    }

    List<String> createdLines() {
        return List.copyOf(createdLines);
    }

    List<String> pinNames() {
        return pins.names();
    }

    String checkText() {
        return check.getText();
    }

    Verdict checkVerdict() {
        return verdict;
    }

    /** Nombre, Flip-flops, Compuertas and Código (tests). */
    List<JLabel> formLabels() {
        return List.copyOf(formLabels);
    }

    /** Everything the step shows, in its one column (tests). */
    JComponent content() {
        return content;
    }

    /** What «Crear» does and what comes after (tests). */
    String helpText() {
        return help.getText() + " " + after.getText() + (tests.isVisible() ? " " + tests.getText() : "");
    }
}
