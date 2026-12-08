package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.ConversionCheck;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.karnaugh.StepFrame;
import cl.almejo.vsim.ui.machine.MachineFixtures;
import cl.almejo.vsim.ui.paint.ColorScheme;
import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Rectangle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Step 5 «Crear»: a small form, a summary of what is made, the check as a banner and what «Crear» does. */
class CreateStepTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static CreateStep createStep() {
        return createStep(MachineFixtures.detector());
    }

    private static CreateStep createStep(StateMachine machine) {
        ConversionAssistantModel model = new ConversionAssistantModel(machine, "Detector 11",
                "circuito-1", "Detector 11 · circuito", name -> Optional.empty(), StandardComponentTypes.registry(),
                Background.inline());
        ConversionAssistant assistant = new ConversionAssistant(model, definition -> { }, () -> ColorScheme.LIGHT,
                () -> false);
        assistant.show(ConversionAssistant.Step.CREATE);
        return assistant.createStep();
    }

    @Test
    void whenTheMachineHasTestsThatCompareWithNothingTheStepSaysTheyWillCompareWithTheNewCircuit() {
        StateMachine tested = MachineFixtures.detector().withTests(List.of(MachineTest.empty("p1", "Uno", 2)));

        assertThat(createStep(tested).helpText())
                .contains("Las pruebas de la máquina quedan comparando con el circuito nuevo");
        assertThat(createStep().helpText()).doesNotContain("quedan comparando");
        StateMachine compared = MachineFixtures.detector().withTests(List.of(
                MachineTest.empty("p1", "Uno", 2).withCompareWith(Optional.of("otro"))));
        assertThat(createStep(compared).helpText()).doesNotContain("quedan comparando");
    }

    @Test
    void theGatesAreTheSameComboTheKarnaughAssistantOffers() {
        assertThat(createStep().gatesChoice().optionTexts()).containsExactly("AND / OR / NOT", "Solo NAND", "Solo NOR");
    }

    @Test
    void theFourLabelsAreOneRightAlignedColumnAndTheNameFieldIsNotAsWideAsTheDialog() {
        CreateStep step = laidOut(createStep(), StepFrame.dialogSize().width);

        List<JLabel> labels = step.formLabels();
        assertThat(labels).extracting(JLabel::getText)
                .containsExactly("Nombre:", "Flip-flops:", "Compuertas:", "Código:");
        assertThat(labels).extracting(label -> bounds(label, step).x).containsOnly(bounds(labels.getFirst(), step).x);
        assertThat(labels).extracting(Component::getWidth).containsOnly(labels.getFirst().getWidth());
        assertThat(labels).extracting(JLabel::getHorizontalAlignment).containsOnly(SwingConstants.RIGHT);
        assertThat(step.nameField().getWidth()).isPositive().isLessThan(step.getWidth() / 2);
    }

    @Test
    void theContentIsTopAlignedAndDoesNotStretchAcrossAWideDialog() {
        CreateStep step = laidOut(createStep(), 1800);

        Rectangle content = bounds(step.content(), step);
        assertThat(content.width).isLessThanOrEqualTo(UIScale.scale(CreateStep.MAXIMUM_WIDTH));
        assertThat(content.y).isLessThan(UIScale.scale(40));
    }

    @Test
    void whatIsCreatedIsASummaryWithThePinsAsChips() {
        CreateStep step = createStep();

        assertThat(step.createdLines()).containsExactly("2 × flip-flop D, con CLR = RST",
                "Compuertas: 1 AND (1 compuerta)");
        assertThat(step.pinNames()).containsExactly("CLK", "RST", "x", "Z");
    }

    @Test
    void aPassingCheckIsAGreenBannerWithItsTick() {
        CreateStep step = createStep();

        assertThat(step.checkVerdict()).isEqualTo(CreateStep.Verdict.PASSED);
        assertThat(step.checkText()).startsWith("✓ El circuito hace lo mismo que la máquina");
    }

    @Test
    void aFailingCheckOrAFailedBuildIsARedBannerAndWorkingIsANeutralOne() {
        ConversionCheck failing = new ConversionCheck(true, 3, 6, true, Optional.of(new ConversionCheck.Mismatch(
                "s1", Map.of("x", true), "Z", true, Value.ZERO, false, false)), false);
        ConversionCheck passing = new ConversionCheck(true, 3, 6, true, Optional.empty(), false);

        assertThat(CreateStep.verdict(false, false, Optional.of(failing))).isEqualTo(CreateStep.Verdict.FAILED);
        assertThat(CreateStep.verdict(true, false, Optional.empty())).isEqualTo(CreateStep.Verdict.FAILED);
        assertThat(CreateStep.verdict(false, true, Optional.of(passing))).isEqualTo(CreateStep.Verdict.WORKING);
        assertThat(CreateStep.verdict(false, false, Optional.of(passing))).isEqualTo(CreateStep.Verdict.PASSED);
        assertThat(CreateStep.verdict(false, false, Optional.empty())).isEqualTo(CreateStep.Verdict.NONE);
    }

    @Test
    void theHelpSaysTheComponentStaysOnThePointerNotNextToTheMachine() {
        assertThat(createStep().helpText()).doesNotContain("al lado de la máquina")
                .contains("puntero", "Esc", "Deshacer", "en lugar de la máquina");

        Messages.initialize(Locale.ENGLISH);

        assertThat(createStep().helpText()).doesNotContain("next to the machine")
                .contains("pointer", "Esc", "Undo", "the machine’s place");
    }

    /** {@code step} at {@code width}, laid out top-down ({@code validate} does nothing without a window). */
    private static CreateStep laidOut(CreateStep step, int width) {
        step.setSize(width, StepFrame.dialogSize().height);
        UiTestSupport.layOut(step);
        return step;
    }

    private static Rectangle bounds(Component part, Component step) {
        return SwingUtilities.convertRectangle(part.getParent(), part.getBounds(), step);
    }
}
