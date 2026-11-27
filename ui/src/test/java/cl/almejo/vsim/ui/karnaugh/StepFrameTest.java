package cl.almejo.vsim.ui.karnaugh;

import cl.almejo.vsim.ui.i18n.Messages;
import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The step frame both assistants share: the step bar, the cards, «Atrás» · «Siguiente» · «Crear» · «Cerrar». */
class StepFrameTest {

    private enum Step { FIRST, SECOND, LAST }

    private final List<Step> asked = new ArrayList<>();
    private final JButton create = new JButton("Crear");
    private int closes;
    private boolean refusing;
    private StepFrame<Step> frame;

    @BeforeEach
    void build() {
        Messages.initialize(Messages.SPANISH);
        Map<Step, Component> panels = new EnumMap<>(Step.class);
        for (Step step : Step.values()) {
            panels.put(step, new JLabel(step.name()));
        }
        frame = new StepFrame<>(Step.class, step -> "paso " + step.name(), panels, this::goTo, () -> closes++,
                new JLabel(), create);
        frame.show(Step.FIRST);
    }

    private boolean goTo(Step target) {
        asked.add(target);
        if (refusing) {
            return false;
        }
        frame.show(target);
        return true;
    }

    @Test
    void theBarHasOneToggleperStepAndTheButtonsReadAsTheKarnaughAssistants() {
        assertThat(frame.stepTitles()).containsExactly("paso FIRST", "paso SECOND", "paso LAST");
        assertThat(frame.buttonTexts()).containsExactly(Messages.text("karnaugh.back"),
                Messages.text("karnaugh.next"), "Crear", Messages.text("karnaugh.close"));
    }

    @Test
    void nextAndBackAskToGoToTheNeighbourAndStopAtTheEnds() {
        frame.back();
        assertThat(asked).isEmpty();

        frame.next();
        frame.next();
        frame.next();

        assertThat(asked).containsExactly(Step.SECOND, Step.LAST);
        assertThat(frame.step()).isEqualTo(Step.LAST);
        assertThat(frame.stepButton(Step.LAST).isSelected()).isTrue();
    }

    @Test
    void aRefusedClickOnTheBarKeepsTheCurrentStepSelected() {
        refusing = true;

        frame.stepButton(Step.LAST).doClick();

        assertThat(asked).containsExactly(Step.LAST);
        assertThat(frame.step()).isEqualTo(Step.FIRST);
        assertThat(frame.stepButton(Step.FIRST).isSelected()).isTrue();
    }

    @Test
    void navigationIsOffWhileBusyAndNextNeedsLeaveToGoOn() {
        frame.updateNavigation(false, true);
        assertThat(frame.backAction().isEnabled()).isFalse();
        assertThat(frame.nextAction().isEnabled()).isTrue();

        frame.updateNavigation(false, false);
        assertThat(frame.nextAction().isEnabled()).isFalse();

        frame.show(Step.SECOND);
        frame.updateNavigation(true, true);
        assertThat(frame.backAction().isEnabled()).isFalse();
        assertThat(frame.nextAction().isEnabled()).isFalse();

        frame.show(Step.LAST);
        frame.updateNavigation(false, true);
        assertThat(frame.backAction().isEnabled()).isTrue();
        assertThat(frame.nextAction().isEnabled()).isFalse();
    }

    @Test
    void theDefaultButtonIsCreateOnTheLastStepAndNextBefore() {
        JRootPane root = new JRootPane();
        JPanel owner = new JPanel();
        root.getContentPane().add(owner);
        frame.layOut(owner);

        frame.updateNavigation(false, true);
        assertThat(root.getDefaultButton()).isSameAs(frame.nextButton());

        frame.show(Step.LAST);
        frame.updateNavigation(false, true);
        assertThat(root.getDefaultButton()).isSameAs(create);
    }

    @Test
    void closeRunsTheCallerAndTheDialogSizeFollowsTheInterfaceSize() {
        frame.closeAction().actionPerformed(null);

        assertThat(closes).isEqualTo(1);
        assertThat(StepFrame.dialogSize()).isEqualTo(new Dimension(UIScale.scale(1000), UIScale.scale(680)));
    }
}
