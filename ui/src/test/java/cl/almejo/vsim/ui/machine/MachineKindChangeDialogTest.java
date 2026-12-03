package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.machine.MachineKindChange;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «⇄ Pasar a Mealy» / «⇄ Pasar a Moore» dialog (hand test round 3): centred on VSim's window, not on the button;
 * previews tall enough to show the whole bundled machines at a readable zoom; the gestures in one quiet line under
 * them instead of a tooltip over the text.
 */
class MachineKindChangeDialogTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static List<StateMachine> bundledMachines() throws Exception {
        List<StateMachine> machines = new ArrayList<>();
        for (String id : BundledExamples.stateMachineIds()) {
            CircuitDocument document = BundledExamples.open(id, StandardComponentTypes.registry());
            document.definitions().stream().flatMap(definition -> definition.machine().stream()).findFirst()
                    .ifPresent(machines::add);
        }
        return machines;
    }

    @Test
    void theDialogIsCentredOnTheWindowNotOnTheButtonThatOpensIt() {
        JPanel window = new JPanel();
        JPanel properties = new JPanel();
        JButton button = new JButton("⇄");
        window.add(properties);
        properties.add(button);

        assertThat(MachineKindChangeQuestions.anchorOf(button)).isSameAs(window);
    }

    @Test
    void thePreviewsShowEveryBundledMachineWholeAtAReadableZoom() throws Exception {
        for (StateMachine machine : bundledMachines()) {
            for (KindChangePreview preview : List.of(MachineKindChange.toMealy(machine),
                    MachineKindChange.toMoore(machine))) {
                for (StateMachine shown : List.of(preview.original(), preview.result())) {
                    MachineMiniature miniature = new MachineMiniature(shown, () -> ColorScheme.LIGHT);
                    Dimension size = miniature.getPreferredSize();
                    miniature.setSize(size);

                    Rectangle2D onScreen = miniature.viewport().documentTransform()
                            .createTransformedShape(MachineElementBounds.ofDiagram(shown).orElseThrow())
                            .getBounds2D();
                    assertThat(miniature.viewport().zoom()).isGreaterThanOrEqualTo(
                            MachineDiagramViewer.READABLE_FLOOR);
                    assertThat(new Rectangle2D.Double(0, 0, size.width, size.height).contains(onScreen))
                            .as("%s whole in %s", onScreen, size).isTrue();
                }
            }
        }
    }

    @Test
    void beforeAndAfterAlwaysHaveTheSameSize() throws Exception {
        for (StateMachine machine : bundledMachines()) {
            for (KindChangePreview preview : List.of(MachineKindChange.toMealy(machine),
                    MachineKindChange.toMoore(machine))) {
                List<MachineMiniature> miniatures = descendants(MachineKindChangePanel.of(preview,
                        () -> ColorScheme.LIGHT)).stream().filter(MachineMiniature.class::isInstance)
                        .map(MachineMiniature.class::cast).toList();
                assertThat(miniatures.get(0).getPreferredSize()).isEqualTo(miniatures.get(1).getPreferredSize());
            }
        }
    }

    @Test
    void theGesturesAreOneQuietLineUnderThePreviewsNotATooltip() throws Exception {
        KindChangePreview preview = MachineKindChange.toMealy(bundledMachines().getFirst());

        JPanel panel = MachineKindChangePanel.of(preview, () -> ColorScheme.LIGHT);

        List<Component> all = descendants(panel);
        List<MachineMiniature> miniatures = all.stream().filter(MachineMiniature.class::isInstance)
                .map(MachineMiniature.class::cast).toList();
        assertThat(miniatures).hasSize(2).allSatisfy(miniature -> assertThat(miniature.getToolTipText()).isNull());
        List<JLabel> hints = all.stream().filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .filter(label -> MachineKindChangePanel.GESTURES_NAME.equals(label.getName())).toList();
        assertThat(hints).singleElement()
                .satisfies(hint -> assertThat(hint.getText()).isEqualTo(Messages.text("machine.viewer.hint")));
        panel.setSize(panel.getPreferredSize());
        layOut(panel);
        JLabel hint = hints.getFirst();
        for (MachineMiniature miniature : miniatures) {
            assertThat(hint.getY()).isGreaterThanOrEqualTo(miniature.getY() + miniature.getHeight());
        }
    }

    @Test
    void anotherViewerKeepsItsHintAsTheTooltip() {
        MachineDiagramViewer viewer = new MachineDiagramViewer(() -> ColorScheme.LIGHT, MachineFixtures.detector());

        assertThat(viewer.getToolTipText()).isEqualTo(Messages.text("machine.viewer.hint"));
    }

    private static void layOut(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layOut(inner);
            }
        }
    }

    private static List<Component> descendants(Container container) {
        List<Component> found = new ArrayList<>();
        for (Component child : container.getComponents()) {
            found.add(child);
            if (child instanceof JComponent inner) {
                found.addAll(descendants(inner));
            }
        }
        return found;
    }
}
