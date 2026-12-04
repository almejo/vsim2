package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.panels.DialogButtons;
import cl.almejo.vsim.ui.panels.TextChanges;
import net.miginfocom.swing.MigLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * What the «¿Qué máquina es?» dialog shows (spec §1, hito 6): the inferred diagram with the unreachable states dashed,
 * the names of the inputs and outputs to change, the states to name (each with the flip-flop values it stands for),
 * «Darles nombre», «Mostrar estados inalcanzables» (off: the states the reset never reaches are left out of the
 * diagram, the names and the machine created), the «Reemplazar la selección por la pieza» box (off), and «Crear la máquina» / «Cancelar». A name
 * that cannot be used says why and keeps «Crear la máquina» off; everything is the {@link MachineInferenceModel}'s.
 */
final class MachineInferencePanel extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int NAME_COLUMNS = 8;
    private static final int STATE_ROWS_SHOWN = 6;

    /** The red of a problem, the scheme's at the moment it paints. */
    private static final class ProblemLabel extends JLabel {

        private static final long serialVersionUID = 1L;
        private final transient Supplier<ColorScheme> scheme;

        ProblemLabel(Supplier<ColorScheme> scheme) {
            this.scheme = scheme;
        }

        @Override
        public Color getForeground() {
            return scheme == null ? super.getForeground() : MachineColors.problem(scheme.get());
        }
    }

    private final transient MachineInferenceModel model;
    private final MachineInferencePreview preview;
    private final JLabel problemLabel;
    private final JButton createButton = new JButton(Messages.text("machine.infer.create"));
    private final JButton cancelButton = new JButton(Messages.text("machine.infer.cancel"));
    private final JButton giveNamesButton = new JButton(Messages.text("machine.infer.giveNames"));
    private final JCheckBox replaceBox = new JCheckBox(Messages.text("machine.infer.replace"));
    private final JCheckBox unreachableBox = new JCheckBox(Messages.text("machine.infer.showUnreachable"));
    private final List<JTextField> inputFields = new ArrayList<>();
    private final List<JTextField> outputFields = new ArrayList<>();
    private final List<JTextField> stateFields = new ArrayList<>();
    private final List<List<JComponent>> stateRows = new ArrayList<>();
    private final List<String> stateIds;

    MachineInferencePanel(MachineInferenceModel model, Supplier<ColorScheme> scheme, Runnable create,
                          Runnable cancel) {
        super(new MigLayout("insets dialog, wrap 2", "[grow, fill][]", "[][grow, fill][]"));
        this.model = Objects.requireNonNull(model, "model");
        this.problemLabel = new ProblemLabel(scheme);
        this.preview = new MachineInferencePreview(scheme, model.machine(), model.unreachableStateIds());
        this.stateIds = model.everyStateId();
        preview.getAccessibleContext().setAccessibleName(Messages.text("machine.infer.preview.accessible"));
        add(new JLabel(summary()), "span 2");
        add(preview, "grow, push");
        add(sidePanel(), "top");
        add(problemLabel, "span 2");
        add(DialogButtons.row(createButton, cancelButton), "span 2, growx");
        createButton.addActionListener(event -> create.run());
        cancelButton.addActionListener(event -> cancel.run());
        giveNamesButton.setToolTipText(Messages.text("machine.infer.giveNames.tooltip"));
        giveNamesButton.addActionListener(event -> giveNames());
        replaceBox.setToolTipText(Messages.text("machine.infer.replace.tooltip"));
        replaceBox.addActionListener(event -> model.setReplaceSelection(replaceBox.isSelected()));
        unreachableBox.setToolTipText(Messages.text("machine.infer.showUnreachable.tooltip"));
        unreachableBox.setEnabled(!model.unreachableStateIds().isEmpty());
        unreachableBox.addActionListener(event -> showUnreachable());
        refresh();
    }

    private String summary() {
        int unreachable = model.unreachableStateIds().size();
        int states = stateIds.size();
        int flipFlops = Integer.numberOfTrailingZeros(states);
        return unreachable == 0 ? Messages.format("machine.infer.summary", flipFlops, states)
                : Messages.format("machine.infer.summary.unreachable", flipFlops, states, unreachable);
    }

    private JComponent sidePanel() {
        JPanel side = new JPanel(new MigLayout("insets 0, wrap 2", "[][grow, fill]"));
        side.add(sectionTitle("machine.infer.inputs"), "span 2");
        if (model.inputDefaults().isEmpty()) {
            side.add(new JLabel(Messages.text("machine.infer.noInputs")), "span 2");
        }
        addPinRows(side, model.inputDefaults(), inputFields, model::inputName, model::setInputName);
        side.add(sectionTitle("machine.infer.outputs"), "span 2, gaptop 8lp");
        addPinRows(side, model.outputDefaults(), outputFields, model::outputName, model::setOutputName);
        side.add(sectionTitle("machine.infer.states"), "span 2, gaptop 8lp");
        side.add(statesPane(), "span 2, growx");
        side.add(unreachableBox, "span 2, gaptop 4lp");
        side.add(giveNamesButton, "span 2, gaptop 4lp");
        side.add(replaceBox, "span 2, gaptop 8lp");
        return side;
    }

    private static JLabel sectionTitle(String key) {
        JLabel title = new JLabel(Messages.text(key));
        title.putClientProperty("FlatLaf.styleClass", "h4");
        return title;
    }

    private void addPinRows(JPanel side, List<String> defaults, List<JTextField> fields,
                            java.util.function.Function<String, String> nameOf, BiConsumer<String, String> rename) {
        for (String defaultName : defaults) {
            JTextField field = new JTextField(nameOf.apply(defaultName), NAME_COLUMNS);
            field.getAccessibleContext().setAccessibleName(Messages.format("machine.infer.pinAccessible",
                    defaultName));
            TextChanges.onChange(field, () -> {
                rename.accept(defaultName, field.getText());
                refresh();
            });
            fields.add(field);
            side.add(new JLabel(defaultName));
            side.add(field);
        }
    }

    private JComponent statesPane() {
        JPanel rows = new JPanel(new MigLayout("insets 0, wrap 3, hidemode 3", "[grow, fill][][]"));
        for (String stateId : stateIds) {
            JTextField field = new JTextField(model.stateName(stateId), NAME_COLUMNS);
            field.getAccessibleContext().setAccessibleName(Messages.format("machine.infer.stateAccessible",
                    model.stateName(stateId)));
            TextChanges.onChange(field, () -> {
                model.setStateName(stateId, field.getText());
                refresh();
            });
            stateFields.add(field);
            rows.add(field);
            JLabel code = new JLabel(model.codeOf(stateId));
            JLabel unreachable = new JLabel(model.unreachableStateIds().contains(stateId)
                    ? Messages.text("machine.infer.unreachable") : "");
            rows.add(code);
            rows.add(unreachable);
            stateRows.add(List.of(field, code, unreachable));
        }
        JScrollPane pane = new JScrollPane(rows, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER) {
            private static final long serialVersionUID = 1L;

            /** Room for every row (hidden or not, so ticking «Mostrar estados inalcanzables» resizes nothing). */
            @Override
            public Dimension getPreferredSize() {
                return sizeForEveryRow(rows, this);
            }

            /** Never narrower than its rows: the last column («sin alcanzar») is not cut. */
            @Override
            public Dimension getMinimumSize() {
                return new Dimension(getPreferredSize().width, super.getMinimumSize().height);
            }
        };
        pane.setBorder(BorderFactory.createEmptyBorder());
        return pane;
    }

    /**
     * The size of {@code pane} for {@code rows} with every row visible, at most {@link #STATE_ROWS_SHOWN} rows high,
     * plus the vertical scroll bar's width when it will be needed. The rows are measured as they are laid out
     * (their gaps and the look and feel's field heights included), then hidden again as they were.
     */
    private Dimension sizeForEveryRow(JPanel rows, JScrollPane pane) {
        List<JComponent> hidden = stateRows.stream().flatMap(List::stream).filter(part -> !part.isVisible()).toList();
        hidden.forEach(part -> part.setVisible(true));
        Dimension allRows = rows.getPreferredSize();
        hidden.forEach(part -> part.setVisible(false));
        int rowHeight = stateFields.isEmpty() ? 0 : allRows.height / stateFields.size();
        int shownHeight = Math.min(allRows.height, STATE_ROWS_SHOWN * rowHeight);
        int scrollBarWidth = shownHeight < allRows.height ? pane.getVerticalScrollBar().getPreferredSize().width : 0;
        Insets border = pane.getInsets();
        return new Dimension(allRows.width + scrollBarWidth + border.left + border.right,
                shownHeight + border.top + border.bottom);
    }

    /** «Mostrar estados inalcanzables»: their rows and dashed circles come and go, and so does what is created. */
    private void showUnreachable() {
        model.setShowUnreachable(unreachableBox.isSelected());
        refresh();
    }

    private void giveNames() {
        model.giveSimpleNames();
        for (int index = 0; index < stateFields.size(); index++) {
            stateFields.get(index).setText(model.stateName(stateIds.get(index)));
        }
        refresh();
    }

    /** The diagram, the problem sentence and «Crear la máquina» follow the model. */
    private void refresh() {
        for (int index = 0; index < stateIds.size(); index++) {
            boolean shown = model.shows(stateIds.get(index));
            stateRows.get(index).forEach(part -> part.setVisible(shown));
        }
        revalidate();
        preview.show(model.machine(), model.showsUnreachable() ? model.unreachableStateIds() : Set.of());
        problemLabel.setText(model.problem().orElse(" "));
        createButton.setEnabled(model.problem().isEmpty());
    }

    JButton createButton() {
        return createButton;
    }

    JButton cancelButton() {
        return cancelButton;
    }

    JButton giveNamesButton() {
        return giveNamesButton;
    }

    JCheckBox unreachableBox() {
        return unreachableBox;
    }

    JCheckBox replaceBox() {
        return replaceBox;
    }

    MachineInferencePreview preview() {
        return preview;
    }

    List<JTextField> inputFields() {
        return inputFields;
    }

    List<JTextField> outputFields() {
        return outputFields;
    }

    List<JTextField> stateFields() {
        return stateFields;
    }

    /** What the panel says is wrong now; blank when nothing is. */
    String problemText() {
        return problemLabel.getText().strip();
    }
}
