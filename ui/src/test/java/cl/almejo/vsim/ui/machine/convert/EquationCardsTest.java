package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.machine.DiagramPoint;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.karnaugh.ColoredExpression;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** Step 4 without a map: one card per equation, coloured terms, each explained in state words. */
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
        ConversionAssistantModel model = new ConversionAssistantModel(trafficLight(), "Semáforo", "circuito-1",
                "Semáforo · circuito", name -> Optional.empty(), StandardComponentTypes.registry(),
                Background.inline());
        model.chooseEncoding(encoding);
        return new ConversionAssistant(model, definition -> { }, () -> ColorScheme.LIGHT, () -> false);
    }

    @Test
    void thereIsOneCardPerEquationTitledWithItsSignal() {
        EquationsStep step = assistant(StateEncoding.BINARY).equationsStep();

        assertThat(step.showsMaps()).isFalse();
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
}
