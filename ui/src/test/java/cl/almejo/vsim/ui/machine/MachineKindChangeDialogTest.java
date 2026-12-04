package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.machine.MachineKindChange;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.panels.DialogButtons;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «⇄ Pasar a Mealy» / «⇄ Pasar a Moore» dialog (hand tests round 3 and 4): centred on VSim's window, not on the
 * button; it fits a 1366 × 768 screen as well as a 1920 × 1080 one, before and after side by side, the same size,
 * showing both machines whole and shaped like them, the text and the buttons always shown; the gestures in one quiet
 * line under them instead of a tooltip over the text.
 */
class MachineKindChangeDialogTest {

    /** The usable screens of the hand tests (a classroom laptop and a desktop). */
    private static final List<Dimension> SCREENS = List.of(new Dimension(1366, 768), new Dimension(1920, 1080));
    /** A window's title bar and borders on the desktop. */
    private static final Insets FRAME = new Insets(37, 4, 4, 4);
    /**
     * How much of the preview, on its fuller side's other side, the diagrams fill at least: the preview follows their
     * shape, so no wide empty band is left under or beside them.
     */
    private static final double MINIMUM_FILL = 0.6;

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
    void onA1366And1920ScreenTheDialogFitsWithBothPreviewsSideBySideAndTheTextAndButtonsShown() throws Exception {
        for (Dimension screen : SCREENS) {
            Dimension room = MachineKindChangeSizing.room(new Rectangle(0, 0, screen.width, screen.height), FRAME);
            List<StateMachine> machines = bundledMachines();
            for (int index = 0; index < machines.size(); index++) {
                StateMachine machine = machines.get(index);
                for (KindChangePreview preview : List.of(MachineKindChange.toMealy(machine),
                        MachineKindChange.toMoore(machine))) {
                    checkTheDialog(preview, room, screen.width + "x" + screen.height + " "
                            + BundledExamples.stateMachineIds().get(index) + " " + preview.direction());
                }
            }
        }
    }

    private static void checkTheDialog(KindChangePreview preview, Dimension room, String description) {
        MachineKindChangePanel.Parts parts = MachineKindChangePanel.build(preview, () -> ColorScheme.LIGHT);
        JButton accept = new JButton(Messages.text("machine.kindChange.accept"));
        JButton cancel = new JButton(Messages.text("dialog.cancel"));
        JScrollPane scroll = DialogButtons.scrolling(parts.panel());
        JPanel whole = new JPanel(new BorderLayout());
        whole.add(scroll, BorderLayout.CENTER);
        whole.add(DialogButtons.row(accept, cancel), BorderLayout.SOUTH);

        Dimension size = MachineKindChangeSizing.fit(whole, parts, room);
        whole.setSize(size);
        layOut(whole);

        assertThat(size.width).as(description).isLessThanOrEqualTo(room.width);
        assertThat(size.height).as(description).isLessThanOrEqualTo(room.height);
        Rectangle before = SwingUtilities.convertRectangle(parts.before().getParent(), parts.before().getBounds(),
                whole);
        Rectangle after = SwingUtilities.convertRectangle(parts.after().getParent(), parts.after().getBounds(), whole);
        assertThat(before.getSize()).as(description).isEqualTo(after.getSize());
        assertThat(before.y).as(description).isEqualTo(after.y);
        assertThat(before.x + before.width).as(description).isLessThanOrEqualTo(after.x);
        assertThat(before.width).as(description).isGreaterThan(size.width / 3);
        Rectangle shown = scroll.getBounds();
        for (Component text : descendants(parts.panel())) {
            if (text instanceof JLabel || text instanceof JTextArea) {
                Rectangle bounds = SwingUtilities.convertRectangle(text.getParent(), text.getBounds(), whole);
                assertThat(shown.contains(bounds)).as("%s: «%s» %s in %s", description, textOf(text), bounds, shown)
                        .isTrue();
            }
        }
        for (JButton button : List.of(accept, cancel)) {
            Rectangle bounds = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), whole);
            assertThat(new Rectangle(size).contains(bounds)).as(description).isTrue();
        }
        Rectangle2D diagrams = MachineElementBounds.ofDiagram(preview.original()).orElseThrow()
                .createUnion(MachineElementBounds.ofDiagram(preview.result()).orElseThrow());
        for (MachineMiniature miniature : List.of(parts.before(), parts.after())) {
            Rectangle2D onScreen = miniature.viewport().documentTransform().createTransformedShape(diagrams)
                    .getBounds2D();
            Rectangle2D area = new Rectangle2D.Double(0, 0, miniature.getWidth(), miniature.getHeight());
            assertThat(area.contains(onScreen)).as("%s: %s whole in %s", description, onScreen, area).isTrue();
            assertThat(Math.min(onScreen.getWidth() / area.getWidth(), onScreen.getHeight() / area.getHeight()))
                    .as("%s: no empty band around %s in %s", description, onScreen, area)
                    .isGreaterThan(MachineDiagramViewer.FIT_SHARE * MINIMUM_FILL);
        }
    }

    private static String textOf(Component component) {
        return component instanceof JLabel label ? label.getText() : ((JTextArea) component).getText();
    }

    @Test
    void theGesturesAreOneQuietLineUnderThePreviewsNotATooltip() throws Exception {
        KindChangePreview preview = MachineKindChange.toMealy(bundledMachines().getFirst());

        JPanel panel = MachineKindChangePanel.build(preview, () -> ColorScheme.LIGHT).panel();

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
