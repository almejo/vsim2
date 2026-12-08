package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.karnaugh.ColoredExpression;
import cl.almejo.vsim.ui.karnaugh.KarnaughMaps;
import cl.almejo.vsim.ui.karnaugh.StepFrame;
import cl.almejo.vsim.ui.machine.MachineFixtures;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Rectangle;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Step 4: one card per equation (its map when there is one, the coloured equation, each term in state words). */
class EquationCardsTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    /** A traffic light: five states and two inputs, so 3 state bits + 2 inputs = 5 variables and no map. */
    private static StateMachine trafficLight() {
        List<MachineState> states = List.of(state("r", "Rojo", 0, "R"), state("v", "Verde", 100, "V"),
                state("p", "Verde parpadeo", 200, "V"), state("a", "Amarillo", 300, "A"),
                state("e", "Espera", 400, ""));
        List<MachineTransition> arrows = List.of(arrow("t1", "r", "v", "N"), arrow("t2", "v", "p", "P"),
                arrow("t3", "p", "a", ""), arrow("t4", "a", "e", ""), arrow("t5", "e", "r", ""));
        return new StateMachine(states, arrows, Optional.of("r"), List.of("N", "P"), List.of("R", "V", "A"), false,
                false, StateMachine.EDGE_RISING, List.of());
    }

    private static MachineState state(String id, String name, int x, String output) {
        List<OutputAssignment> outputs = output.isEmpty() ? List.of() : List.of(new OutputAssignment(output, true));
        return new MachineState(id, name, new DiagramPoint(x, 0), outputs);
    }

    private static MachineTransition arrow(String id, String from, String to, String condition) {
        return new MachineTransition(id, from, to, condition, List.of());
    }

    private ConversionAssistant assistant(StateEncoding encoding) {
        return assistant(trafficLight(), encoding);
    }

    private ConversionAssistant assistant(StateMachine machine, StateEncoding encoding) {
        ConversionAssistantModel model = new ConversionAssistantModel(machine, "Semáforo", "circuito-1",
                "Semáforo · circuito", name -> Optional.empty(), StandardComponentTypes.registry(),
                Background.inline());
        model.chooseEncoding(encoding);
        return new ConversionAssistant(model, definition -> { }, () -> ColorScheme.LIGHT, () -> false);
    }

    /** The traffic light with a third input read by an arrow: 3 state bits + 3 inputs = 6 variables, too many. */
    private static StateMachine trafficLightWithThreeInputs() {
        StateMachine light = trafficLight();
        List<MachineTransition> arrows = light.transitions().stream()
                .map(arrow -> arrow.id().equals("t3") ? arrow("t3", "p", "a", "M") : arrow).toList();
        return new StateMachine(light.states(), arrows, light.initialStateId(), List.of("N", "P", "M"),
                light.outputNames(), false, false, StateMachine.EDGE_RISING, List.of());
    }

    @Test
    void fiveVariablesGiveEachCardTwoMapsOnePerValueOfTheFirstStateBit() {
        EquationsStep step = assistant(StateEncoding.BINARY).equationsStep();

        assertThat(step.showsMaps()).isTrue();
        assertThat(step.equationCards()).allSatisfy(card -> {
            KarnaughMaps maps = card.maps().orElseThrow();
            assertThat(maps.mapCount()).isEqualTo(2);
            assertThat(maps.titles()).containsExactly("Q2 = 0", "Q2 = 1");
        });
        assertThat(step.texts()).anyMatch(text -> text.contains("uno con Q2 = 0 y otro con Q2 = 1"));
    }

    @Test
    void sixVariablesGiveCardsWithoutAMapAndSayWhy() {
        EquationsStep step = assistant(trafficLightWithThreeInputs(), StateEncoding.BINARY).equationsStep();

        assertThat(step.showsMaps()).isFalse();
        assertThat(step.equationCards()).isNotEmpty().allSatisfy(card -> assertThat(card.maps()).isEmpty());
        assertThat(step.texts()).anyMatch(text -> text.startsWith(
                "Son 6 variables (bits de estado y entradas): los mapas de Karnaugh se leen bien hasta 5."));
    }

    @Test
    void thereIsOneCardPerEquationTitledWithItsSignal() {
        EquationsStep step = assistant(StateEncoding.BINARY).equationsStep();

        assertThat(step.equationCards()).extracting(EquationCard::title)
                .containsExactly("D2", "D1", "D0", "R", "V", "A");
    }

    @Test
    void theEquationIsColouredTermByTermLikeTheKarnaughAssistant() {
        EquationCard card = assistant(StateEncoding.BINARY).equationsStep().equationCards().getFirst();

        List<ColoredExpression.Run> coloured = card.equation().runs().stream()
                .filter(run -> run.colorIndex() >= 0).toList();

        assertThat(coloured).isNotEmpty();
        assertThat(coloured).extracting(ColoredExpression.Run::colorIndex)
                .containsExactlyElementsOf(java.util.stream.IntStream.range(0, coloured.size()).boxed().toList());
        assertThat(card.lines()).hasSize(coloured.size());
        assertThat(card.lines()).extracting(EquationCard.Line::colorIndex)
                .containsExactlyElementsOf(coloured.stream().map(ColoredExpression.Run::colorIndex).toList());
    }

    @Test
    void eachTermIsExplainedInStateWordsAndKeepsItsBitsForTheTooltip() {
        EquationsStep step = assistant(StateEncoding.BINARY).equationsStep();

        List<EquationCard.Line> lines = step.equationCards().stream().flatMap(card -> card.lines().stream())
                .toList();

        assertThat(lines).isNotEmpty();
        assertThat(lines).allSatisfy(line -> assertThat(line.explanation()).startsWith("Vale 1 en "));
        assertThat(lines).anyMatch(line -> line.explanation().contains("Rojo") && line.explanation().contains("N = 1"));
        assertThat(lines).anyMatch(line -> line.bits().contains("Q2 = 0"));
        assertThat(lines).noneMatch(line -> line.explanation().contains("Q2"));
    }

    @Test
    void grayCodesAreReadToo() {
        EquationsStep step = assistant(StateEncoding.GRAY).equationsStep();

        assertThat(step.equationCards()).hasSize(6);
        assertThat(step.equationCards().stream().flatMap(card -> card.lines().stream()))
                .allSatisfy(line -> assertThat(line.explanation()).startsWith("Vale 1 en "));
    }

    @Test
    void oneFlipFlopPerStateKeepsOneCardPerEquationToo() {
        EquationsStep step = assistant(StateEncoding.ONE_HOT).equationsStep();

        assertThat(step.equationCards()).extracting(EquationCard::title).contains("DRojo", "DEspera", "R");
    }

    @Test
    void withFewVariablesEachCardHasItsMapAndBesideItTheEquationOverTheLines() {
        EquationsStep step = laidOut(assistant(MachineFixtures.detector(), StateEncoding.GRAY).equationsStep(),
                StepFrame.dialogSize().width);

        assertThat(step.showsMaps()).isTrue();
        assertThat(step.equationCards()).extracting(EquationCard::title).containsExactly("D1", "D0", "Z");
        assertThat(step.equationCards()).allSatisfy(card -> {
            KarnaughMaps maps = card.maps().orElseThrow();
            assertThat(maps.mapCount()).isEqualTo(1);
            assertThat(card.lines()).isNotEmpty();
            assertThat(card.mapsBeside()).isTrue();
            assertThat(right(maps, card)).isLessThanOrEqualTo(left(card.equation(), card));
            assertThat(bottom(card.equation(), card)).isLessThanOrEqualTo(top(card.lineRow(0), card));
        });
        assertThat(step.texts()).contains("D1", "D1 = Q0·x");
    }

    @Test
    void aFourVariableCardPutsItsMapOnTheLeftAndTheEquationBesideItAtTheDialogWidth() {
        EquationsStep step = laidOut(assistant(trafficLightWithOneInput(), StateEncoding.BINARY).equationsStep(),
                StepFrame.dialogSize().width);

        assertThat(step.equationCards()).isNotEmpty().allSatisfy(card -> {
            KarnaughMaps maps = card.maps().orElseThrow();
            assertThat(maps.mapCount()).isEqualTo(1);
            assertThat(card.mapsBeside()).isTrue();
            assertThat(left(maps, card)).as("the map starts at the card's left").isLessThan(card.getWidth() / 10);
            assertThat(right(maps, card)).isLessThanOrEqualTo(left(card.equation(), card));
            assertThat(top(card.equation(), card)).as("the equation is at the map's top")
                    .isLessThanOrEqualTo(top(maps, card) + 4);
        });
    }

    @Test
    void fiveVariablesPutTheTwoMapsOnTopOnTheLeftAndTheEquationBelow() {
        EquationsStep step = laidOut(assistant(StateEncoding.BINARY).equationsStep(), StepFrame.dialogSize().width);

        assertThat(step.equationCards()).isNotEmpty().allSatisfy(card -> {
            KarnaughMaps maps = card.maps().orElseThrow();
            assertThat(card.mapsBeside()).isFalse();
            assertThat(left(maps, card)).as("never right-aligned").isLessThan(card.getWidth() / 10);
            assertThat(bottom(maps, card)).isLessThanOrEqualTo(top(card.equation(), card));
        });
    }

    @Test
    void aNarrowDialogPutsEvenASmallMapOnTopAndWideningItPutsTheMapBesideAgain() {
        EquationsStep step = laidOut(assistant(trafficLightWithOneInput(), StateEncoding.BINARY).equationsStep(),
                420);
        EquationCard card = step.equationCards().getFirst();
        KarnaughMaps maps = card.maps().orElseThrow();

        assertThat(card.mapsBeside()).isFalse();
        assertThat(left(maps, card)).isLessThan(card.getWidth() / 10);
        assertThat(bottom(maps, card)).isLessThanOrEqualTo(top(card.equation(), card));

        laidOut(step, StepFrame.dialogSize().width);

        assertThat(card.mapsBeside()).isTrue();
        assertThat(right(maps, card)).isLessThanOrEqualTo(left(card.equation(), card));
    }

    /**
     * {@code step} at {@code width} (the dialog's height), laid out top-down as a shown dialog would ({@code validate}
     * does nothing without a window).
     */
    private static EquationsStep laidOut(EquationsStep step, int width) {
        step.setSize(width, StepFrame.dialogSize().height);
        UiTestSupport.layOut(step);
        return step;
    }

    private static Rectangle bounds(Component part, Component card) {
        return SwingUtilities.convertRectangle(part.getParent(), part.getBounds(), card);
    }

    private static int left(Component part, Component card) {
        return bounds(part, card).x;
    }

    private static int right(Component part, Component card) {
        Rectangle bounds = bounds(part, card);
        return bounds.x + bounds.width;
    }

    private static int top(Component part, Component card) {
        return bounds(part, card).y;
    }

    private static int bottom(Component part, Component card) {
        Rectangle bounds = bounds(part, card);
        return bounds.y + bounds.height;
    }

    /** The traffic light read by N alone: 3 state bits + 1 input = 4 variables, one map. */
    private static StateMachine trafficLightWithOneInput() {
        StateMachine light = trafficLight();
        List<MachineTransition> arrows = light.transitions().stream()
                .map(arrow -> arrow.id().equals("t2") ? arrow("t2", "v", "p", "") : arrow).toList();
        return new StateMachine(light.states(), arrows, light.initialStateId(), List.of("N"),
                light.outputNames(), false, false, StateMachine.EDGE_RISING, List.of());
    }

    @Test
    void hoveringAGroupLightsItsTermAndLineAndTheLineLightsTheGroup() {
        EquationCard card = assistant(MachineFixtures.detector(), StateEncoding.GRAY).equationsStep()
                .equationCards().getFirst();
        KarnaughMaps maps = card.maps().orElseThrow();
        assertThat(card.highlightedLine()).as("nothing explained before the mouse comes").isEqualTo(-1);

        card.hover().setGroup(0);

        assertThat(card.highlightedLine()).isZero();
        assertThat(card.equation().emphasized()).isZero();
        assertThat(card.whyText()).contains("Queda ");

        card.hover().setGroup(-1);
        card.pointAtLine(0);

        assertThat(maps.explainedGroup()).isZero();
    }

    private static EquationCard card(EquationsStep step, String title) {
        return step.equationCards().stream().filter(card -> card.title().equals(title)).findFirst().orElseThrow();
    }

    @Test
    void aOneFlipFlopCardGivesEachTermItsOwnColourAndALineWithAMatchingPill() {
        EquationCard card = card(assistant(StateEncoding.ONE_HOT).equationsStep(), "DVerde");

        List<EquationCard.Line> termLines = card.lines().stream().filter(line -> line.colorIndex() >= 0).toList();
        List<Integer> colours = card.equation().runs().stream().map(ColoredExpression.Run::colorIndex)
                .filter(colour -> colour >= 0).toList();

        assertThat(termLines).hasSize(2);
        assertThat(colours).containsExactly(0, 1);
        assertThat(termLines).extracting(EquationCard.Line::colorIndex).containsExactlyElementsOf(colours);
        assertThat(termLines).extracting(EquationCard.Line::term).allSatisfy(term -> assertThat(card.equation().text())
                .contains(term));
        assertThat(termLines.getFirst().explanation()).contains("Rojo").contains("N");
        assertThat(card.equation().text()).startsWith("DVerde = ");
    }

    @Test
    void hoveringATermOfAOneFlipFlopCardLightsItsLineAndHoveringALineLightsItsTerm() {
        EquationCard card = card(assistant(StateEncoding.ONE_HOT).equationsStep(), "DVerde");
        assertThat(card.highlightedLine()).isEqualTo(-1);

        card.hover().setGroup(1);

        assertThat(card.highlightedLine()).isEqualTo(card.lines().indexOf(card.lines().stream()
                .filter(line -> line.colorIndex() == 1).findFirst().orElseThrow()));
        assertThat(card.equation().emphasized()).isEqualTo(1);

        card.hover().setGroup(-1);
        card.pointAtLine(card.lines().indexOf(card.lines().stream().filter(line -> line.colorIndex() == 0)
                .findFirst().orElseThrow()));

        assertThat(card.equation().emphasized()).isZero();
        card.hover().togglePin(0);
        assertThat(card.hover().pinnedGroup()).isZero();
    }

    @Test
    void theComplementOfAnInitialStatesSumKeepsItsTermsColouredInsideTheParentheses() {
        EquationCard card = card(assistant(StateEncoding.ONE_HOT).equationsStep(), "DRojo");

        assertThat(card.equation().runs()).extracting(ColoredExpression.Run::colorIndex).contains(0, 1);
        assertThat(card.equation().text()).endsWith(")'");
        assertThat(card.lines().stream().filter(line -> line.colorIndex() >= 0)).hasSize(2);
    }

    @Test
    void anOutputReadFromTheStatesFollowsTheSameShape() {
        EquationCard card = card(assistant(StateEncoding.ONE_HOT).equationsStep(), "R");

        assertThat(card.equation().text()).isEqualTo("R = QRojo'");
        assertThat(card.equation().runs()).extracting(ColoredExpression.Run::colorIndex).contains(0);
        assertThat(card.lines().getFirst().colorIndex()).isZero();
        assertThat(card.lines().getFirst().explanation()).contains("Rojo");
    }

    /** Two states and a bus of inputs s0, s1 whose conditions read the bits by name. */
    private static StateMachine busMachine() {
        List<MachineState> states = List.of(state("n", "Normal", 0, ""), state("a", "Alarma", 100, "S"));
        List<MachineTransition> arrows = List.of(arrow("t1", "n", "a", "s0 + s1"), arrow("t2", "a", "n", "s0'"));
        return new StateMachine(states, arrows, Optional.of("n"), List.of("s0", "s1"), List.of("S"), true, false,
                StateMachine.EDGE_RISING, List.of());
    }

    @Test
    void aBusInputsBitsAreCalledAsTheConditionsCallThemInEveryEquation() {
        for (StateEncoding encoding : List.of(StateEncoding.ONE_HOT, StateEncoding.BINARY, StateEncoding.GRAY)) {
            ConversionAssistant assistant = assistant(busMachine(), encoding);
            List<String> texts = assistant.equationsStep().texts();
            String all = String.join("\n", texts);

            assertThat(all).as(encoding.name()).contains("s0").doesNotContain("in0").doesNotContain("in1");
        }
    }
}
