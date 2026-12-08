package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import net.miginfocom.swing.MigLayout;

import javax.accessibility.AccessibleRole;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Graphics;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The bar over a machine's diagram in test mode (plan 2026-11-14, hito 4; mockup flow F): «Modo prueba · lo que pase
 * aquí no afecta al circuito» with «Salir de la prueba» while the diagram is as in the circuit, and «Modo prueba ·
 * cambiaste el diagrama: es un borrador…» with «Aplicar» and «Dejar como estaba» once it changed; «La máquina cambió
 * afuera» is added when the circuit's machine changed meanwhile. A real panel, so its buttons take the focus and a
 * screen reader reads it. Its colour is the scheme's, read each time it is painted. «Comparar con» is a combo of the
 * circuit's components with the machine's pins: choosing one makes the chosen test run it beside the machine.
 */
final class MachineTestBar extends JPanel {

    private static final long serialVersionUID = 1L;

    private final transient Supplier<ColorScheme> scheme;
    private final JLabel message = new JLabel();
    private final JButton exitButton = new JButton(Messages.text("machine.test.exit"));
    private final JButton applyButton = new JButton(Messages.text("machine.test.apply"));
    private final JButton keepButton = new JButton(Messages.text("machine.test.keep"));
    private final JLabel compareLabel = new JLabel(Messages.text("machine.test.compare.label"));
    private final JComboBox<String> comparisonBox = new JComboBox<>();
    /** The component each item of {@link #comparisonBox} stands for; empty for «(nada)». */
    private final List<Optional<String>> itemIds = new ArrayList<>();
    private final transient Consumer<Optional<String>> compare;
    private boolean updatingComparison;
    private MachineTestComparison shownComparison;
    private String comparisonProblem = "";
    private boolean lastDiagramChanged;
    private boolean lastChangedOutside;

    /**
     * @param exit  «Salir de la prueba»
     * @param apply «Aplicar»
     * @param keep  «Dejar como estaba»
     * @param compare «Comparar con»: the component chosen (empty: nothing)
     */
    MachineTestBar(Supplier<ColorScheme> scheme, Runnable exit, Runnable apply, Runnable keep,
                   Consumer<Optional<String>> compare) {
        super(new MigLayout("insets 4lp 8lp 4lp 8lp, gap 8lp", "[grow, fill]push[][][][][]", "[center]"));
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.compare = Objects.requireNonNull(compare, "compare");
        setOpaque(true);
        exitButton.setToolTipText(Messages.text("machine.test.exit.tooltip"));
        applyButton.setToolTipText(Messages.text("machine.test.apply.tooltip"));
        keepButton.setToolTipText(Messages.text("machine.test.keep.tooltip"));
        exitButton.addActionListener(event -> exit.run());
        applyButton.addActionListener(event -> apply.run());
        keepButton.addActionListener(event -> keep.run());
        comparisonBox.setToolTipText(Messages.text("machine.test.compare.tooltip"));
        comparisonBox.getAccessibleContext().setAccessibleName(Messages.text("machine.test.compare.label"));
        compareLabel.setLabelFor(comparisonBox);
        comparisonBox.addActionListener(event -> comparisonChosen());
        setComparison(MachineTestComparison.NONE);
        add(message, "wmin 0");
        add(compareLabel);
        add(comparisonBox);
        add(exitButton);
        add(applyButton);
        add(keepButton);
        getAccessibleContext().setAccessibleName(Messages.text("machine.test.bar.name"));
        show(false, false);
    }

    /** Shows the bar for a draft whose diagram {@code diagramChanged}, and whether the circuit's machine changed. */
    void show(boolean diagramChanged, boolean changedOutside) {
        lastDiagramChanged = diagramChanged;
        lastChangedOutside = changedOutside;
        String text = Messages.text(diagramChanged ? "machine.test.bar.changed" : "machine.test.bar.clean");
        if (changedOutside) {
            text = Messages.format("machine.test.bar.withOutside", text, Messages.text("machine.test.bar.outside"));
        }
        if (!comparisonProblem.isEmpty()) {
            text = Messages.format("machine.test.bar.withOutside", text, comparisonProblem);
        }
        message.setText(text);
        message.setToolTipText(text);
        getAccessibleContext().setAccessibleDescription(text);
        exitButton.setVisible(!diagramChanged);
        applyButton.setVisible(diagramChanged);
        keepButton.setVisible(diagramChanged);
        revalidate();
        repaint();
    }

    /**
     * Shows «Comparar con» as {@code comparison} says: «(nada)», the components with the machine's pins, and, when the
     * chosen one is gone or no longer has them, a last item saying so (and the bar's message too).
     */
    void setComparison(MachineTestComparison comparison) {
        MachineTestComparison offered = comparison.withoutReading();
        if (offered.equals(shownComparison)) {
            return; // only what the combo shows rebuilds it: a popup open meanwhile stays
        }
        shownComparison = offered;
        updatingComparison = true;
        try {
            comparisonBox.removeAllItems();
            itemIds.clear();
            addItem(Messages.text("machine.test.compare.nothing"), Optional.empty());
            for (MachineTestComparison.Choice choice : comparison.choices()) {
                addItem(choice.name(), Optional.of(choice.definitionId()));
            }
            int selected = comparison.chosenId()
                    .map(id -> comparison.choices().stream().map(MachineTestComparison.Choice::definitionId).toList()
                            .indexOf(id) + 1)
                    .orElse(0);
            if (comparison.state() == MachineTestComparison.State.MISSING
                    || comparison.state() == MachineTestComparison.State.OTHER_PINS) {
                addItem(Messages.text(comparison.state() == MachineTestComparison.State.MISSING
                        ? "machine.test.compare.missing" : "machine.test.compare.otherPins"), comparison.chosenId());
                selected = itemIds.size() - 1;
            }
            comparisonBox.setSelectedIndex(selected);
        } finally {
            updatingComparison = false;
        }
        comparisonProblem = switch (comparison.state()) {
            case MISSING -> Messages.text("machine.test.compare.problem.missing");
            case OTHER_PINS -> Messages.text("machine.test.compare.problem.otherPins");
            case FAILED -> Messages.format("machine.test.compare.problem.failed", comparison.failure().orElse(""));
            default -> "";
        };
        show(lastDiagramChanged, lastChangedOutside);
    }

    private void addItem(String text, Optional<String> definitionId) {
        comparisonBox.addItem(text);
        itemIds.add(definitionId);
    }

    private void comparisonChosen() {
        int index = comparisonBox.getSelectedIndex();
        if (!updatingComparison && index >= 0) {
            compare.accept(itemIds.get(index));
        }
    }

    /** The texts of «Comparar con»'s items, in order. */
    List<String> comparisonItems() {
        List<String> items = new ArrayList<>();
        for (int index = 0; index < comparisonBox.getItemCount(); index++) {
            items.add(comparisonBox.getItemAt(index));
        }
        return items;
    }

    /** Chooses the item {@code index} of «Comparar con», as the user would. */
    void chooseComparison(int index) {
        comparisonBox.setSelectedIndex(index);
    }

    JComboBox<String> comparisonBox() {
        return comparisonBox;
    }

    /** What the bar says now. */
    String message() {
        return message.getText();
    }

    JButton exitButton() {
        return exitButton;
    }

    JButton applyButton() {
        return applyButton;
    }

    JButton keepButton() {
        return keepButton;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        ColorScheme colours = scheme.get();
        graphics.setColor(MachineColors.testModeBar(colours));
        graphics.fillRect(0, 0, getWidth(), getHeight());
        message.setForeground(colours.text());
    }

    @Override
    public javax.accessibility.AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJPanel() {
                private static final long serialVersionUID = 1L;

                @Override
                public AccessibleRole getAccessibleRole() {
                    return AccessibleRole.TOOL_BAR;
                }
            };
        }
        return accessibleContext;
    }
}
