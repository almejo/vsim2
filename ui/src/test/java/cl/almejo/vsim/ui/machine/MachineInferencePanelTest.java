package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.infer.InferenceNames;
import cl.almejo.vsim.core.machine.infer.InferenceResult;
import cl.almejo.vsim.core.machine.infer.InferredMachine;
import cl.almejo.vsim.core.machine.infer.MachineInference;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The «¿Qué máquina es?» dialog's content, headless: names, problems, the S0… names, the dashed states. */
class MachineInferencePanelTest {

    private final List<String> events = new ArrayList<>();
    private OpenDocument openDocument;
    private MachineInferenceModel model;
    private MachineInferencePanel panel;
    private InferredMachine inferredCounter;

    @BeforeEach
    void build() {
        Messages.initialize(Messages.SPANISH);
        openDocument = OpenDocument.createEmpty(StandardComponentTypes.registry());
        InferenceFixtures.twoBitCounter(openDocument);
        InferenceResult result = MachineInference.infer(openDocument.document(), Set.of(), openDocument.registry(),
                InferenceNames.DEFAULTS);
        InferredMachine counter = ((InferenceResult.Inferred) result).machine();
        inferredCounter = counter;
        InferredMachine withAnUnreachableState = new InferredMachine(counter.machine(), Set.of("s11"),
                counter.inputNames(), counter.outputNames(), counter.stateBitNames());
        model = new MachineInferenceModel(withAnUnreachableState);
        panel = new MachineInferencePanel(model, () -> ColorScheme.LIGHT, () -> events.add("create"),
                () -> events.add("cancel"));
    }

    @AfterEach
    void close() {
        openDocument.close();
    }

    @Test
    void itShowsOneFieldForEachOutputAndReachedStateAndHidesTheUnreachableOnes() {
        assertThat(panel.outputFields()).extracting(field -> field.getText()).containsExactly("A", "B");
        assertThat(panel.inputFields()).isEmpty();
        assertThat(visibleStateNames()).containsExactly("S0", "S1", "S2");
        assertThat(panel.preview().dashedStateIds()).isEmpty();
        assertThat(panel.unreachableBox().getText()).isEqualTo("Mostrar estados inalcanzables");
        assertThat(panel.unreachableBox().isSelected()).isFalse();
        assertThat(panel.unreachableBox().isEnabled()).isTrue();
        assertThat(panel.createButton().isEnabled()).isTrue();
        assertThat(panel.replaceBox().isSelected()).isFalse();
    }

    @Test
    void showingTheUnreachableStatesDashesThemAndCreatesThemToo() {
        panel.unreachableBox().doClick(0);

        assertThat(visibleStateNames()).containsExactly("S0", "S1", "S2", "S3");
        assertThat(panel.preview().dashedStateIds()).containsExactly("s11");
        assertThat(model.machine().states()).hasSize(4);

        panel.unreachableBox().doClick(0);

        assertThat(model.machine().states()).hasSize(3);
    }

    @Test
    void anUnreachableStateShownDashedHasNoProblemRingOrBadgeBecauseTheDashesAndTheLabelAlreadySayIt() {
        InferredMachine counter = inferredCounter;
        StateMachine withoutArrowsToS11 = counter.machine().withTransitions(counter.machine().transitions().stream()
                .filter(transition -> !transition.toId().equals("s11")).toList());
        MachineInferenceModel unreachableModel = new MachineInferenceModel(new InferredMachine(withoutArrowsToS11,
                Set.of("s11"), counter.inputNames(), counter.outputNames(), counter.stateBitNames()));
        MachineInferencePanel unreachablePanel = new MachineInferencePanel(unreachableModel, () -> ColorScheme.LIGHT,
                () -> events.add("create"), () -> events.add("cancel"));

        unreachablePanel.unreachableBox().doClick(0);

        assertThat(MachineChecks.check(unreachableModel.machine())).extracting(MachineFinding::kind)
                .contains(MachineFinding.Kind.UNREACHABLE_STATE);
        assertThat(unreachablePanel.preview().dashedStateIds()).containsExactly("s11");
        assertThat(unreachablePanel.preview().glows().ofState("s11")).isEmpty();
        assertThat(unreachablePanel.preview().glows().findingsOfState("s11")).isEmpty();
    }

    @Test
    void theUnreachableLabelOfAStateRowIsNotCutAtOneHundredPercent() throws Exception {
        javax.swing.LookAndFeel original = javax.swing.UIManager.getLookAndFeel();
        try {
            javax.swing.UIManager.setLookAndFeel(
                    cl.almejo.vsim.ui.theme.FlatLafInstaller.lookAndFeel("linux", false));
            checkTheLabelIsNotCut();
        } finally {
            javax.swing.UIManager.setLookAndFeel(original);
        }
    }

    @Test
    void theUnreachableLabelOfAStateRowIsNotCutAtTwoHundredPercent() throws Exception {
        cl.almejo.vsim.ui.UiTestSupport.atDoubleUiScale(this::checkTheLabelIsNotCut);
    }

    private void checkTheLabelIsNotCut() {
        MachineInferencePanel fresh = new MachineInferencePanel(model, () -> ColorScheme.LIGHT,
                () -> events.add("create"), () -> events.add("cancel"));
        fresh.unreachableBox().doClick(0);
        fresh.setSize(fresh.getPreferredSize());
        layOut(fresh);

        List<javax.swing.JLabel> labels = new ArrayList<>();
        collectLabels(fresh, Messages.text("machine.infer.unreachable"), labels);
        assertThat(labels).hasSize(1);
        javax.swing.JLabel label = labels.getFirst();
        javax.swing.JScrollPane pane = (javax.swing.JScrollPane) label.getParent().getParent().getParent();
        assertThat(pane.getHorizontalScrollBar().isVisible()).as("horizontal bar").isFalse();
        assertThat(pane.getVerticalScrollBar().isVisible()).as("vertical bar").isFalse();
        assertThat(label.getWidth()).isGreaterThanOrEqualTo(label.getPreferredSize().width);
        assertThat(label.getX() + label.getWidth()).isLessThanOrEqualTo(pane.getViewport().getWidth());
    }

    private static void layOut(java.awt.Container container) {
        container.doLayout();
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof java.awt.Container nested) {
                layOut(nested);
            }
        }
    }

    private static void collectLabels(java.awt.Container container, String text, List<javax.swing.JLabel> found) {
        for (java.awt.Component child : container.getComponents()) {
            if (child instanceof javax.swing.JLabel label && text.equals(label.getText())) {
                found.add(label);
            }
            if (child instanceof java.awt.Container nested) {
                collectLabels(nested, text, found);
            }
        }
    }

    private List<String> visibleStateNames() {
        return panel.stateFields().stream().filter(java.awt.Component::isVisible).map(field -> field.getText())
                .toList();
    }

    @Test
    void thePreviewPaintsTheDiagramHeadless() {
        panel.preview().setSize(520, 380);
        BufferedImage image = new BufferedImage(520, 380, BufferedImage.TYPE_INT_ARGB);

        panel.preview().paint(image.getGraphics());

        assertThat(distinctColours(image)).as("more than the background").isGreaterThan(3);
    }

    @Test
    void aNameThatCannotBeUsedSaysWhyAndKeepsCreateOff() {
        panel.outputFields().getFirst().setText("9x");

        assertThat(panel.problemText()).contains("9x");
        assertThat(panel.createButton().isEnabled()).isFalse();

        panel.outputFields().getFirst().setText("Alto");

        assertThat(panel.problemText()).isEmpty();
        assertThat(panel.createButton().isEnabled()).isTrue();
        assertThat(model.machine().outputNames()).containsExactly("Alto", "B");
    }

    @Test
    void theStateFieldsArriveNamedAndTheUnreachableOnesContinueTheNumbering() {
        assertThat(visibleStateNames()).containsExactly("S0", "S1", "S2");
        panel.unreachableBox().doClick(0);

        assertThat(panel.stateFields()).extracting(field -> field.getText()).containsExactly("S0", "S1", "S2", "S3");
        assertThat(model.stateName("s10")).isEqualTo("S2");
    }

    @Test
    void aStateNameEditedInTheListIsTheOneCreated() {
        panel.stateFields().get(1).setText("Espera");

        assertThat(panel.problemText()).isEmpty();
        assertThat(panel.createButton().isEnabled()).isTrue();
        assertThat(model.machine().state("s01").orElseThrow().name()).isEqualTo("Espera");
    }

    @Test
    void noBundleKeepsTheGiveNamesButton() {
        assertThat(java.util.ResourceBundle.getBundle("i18n.messages", java.util.Locale.ROOT).keySet())
                .noneMatch(key -> key.startsWith("machine.infer.giveNames"));
    }

    @Test
    void theReplaceBoxAndTheButtonsReachTheModelAndTheCaller() {
        panel.replaceBox().doClick(0);
        panel.createButton().doClick(0);
        panel.cancelButton().doClick(0);

        assertThat(model.replaceSelection()).isTrue();
        assertThat(events).containsExactly("create", "cancel");
    }

    private static int distinctColours(BufferedImage image) {
        Set<Integer> colours = new java.util.HashSet<>();
        for (int y = 0; y < image.getHeight(); y += 2) {
            for (int x = 0; x < image.getWidth(); x += 2) {
                colours.add(image.getRGB(x, y));
            }
        }
        return colours.size();
    }
}
