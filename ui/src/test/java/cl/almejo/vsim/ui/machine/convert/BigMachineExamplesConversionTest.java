package cl.almejo.vsim.ui.machine.convert;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.convert.StateEncoding;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.karnaugh.Background;
import cl.almejo.vsim.ui.paint.ColorScheme;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The bundled machine examples show each case of «Máquinas grandes» when converted: Semáforo (2 variables) a map
 * each, «Portón» (5) two maps per equation, «Cerradura» (6) no maps and the «Son 6 variables» sentence; with one
 * flip-flop per state no maps at all.
 */
class BigMachineExamplesConversionTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static ConversionAssistant assistant(String exampleId, StateEncoding encoding)
            throws CircuitFormatException {
        StateMachine machine = BundledExamples.open(exampleId, StandardComponentTypes.registry()).definitions().stream()
                .flatMap(definition -> definition.machine().stream()).findFirst().orElseThrow();
        ConversionAssistantModel model = new ConversionAssistantModel(machine, exampleId, "circuito-1",
                exampleId + " · circuito", name -> Optional.empty(), StandardComponentTypes.registry(),
                Background.inline());
        model.chooseEncoding(encoding);
        return new ConversionAssistant(model, definition -> { }, () -> ColorScheme.LIGHT, () -> false);
    }

    @Test
    void semaforoShowsOneMapPerEquation() throws CircuitFormatException {
        EquationsStep step = assistant("semaforo", StateEncoding.GRAY).equationsStep();

        assertThat(step.showsMaps()).isTrue();
        assertThat(step.equationCards()).isNotEmpty().allSatisfy(card ->
                assertThat(card.maps().orElseThrow().mapCount()).isEqualTo(1));
    }

    @Test
    void portonHasFiveVariablesAndShowsTwoMapsPerEquation() throws CircuitFormatException {
        EquationsStep step = assistant("porton", StateEncoding.GRAY).equationsStep();

        assertThat(step.showsMaps()).isTrue();
        assertThat(step.equationCards()).isNotEmpty().allSatisfy(card ->
                assertThat(card.maps().orElseThrow().mapCount()).isEqualTo(2));
        assertThat(step.texts()).anyMatch(text -> text.contains("Son 5 variables, así que cada mapa va en dos"));
    }

    @Test
    void cerraduraHasSixVariablesAndShowsNoMapsAndSaysWhy() throws CircuitFormatException {
        EquationsStep step = assistant("cerradura", StateEncoding.GRAY).equationsStep();

        assertThat(step.showsMaps()).isFalse();
        assertThat(step.equationCards()).isNotEmpty().allSatisfy(card -> assertThat(card.maps()).isEmpty());
        assertThat(step.texts()).anyMatch(text -> text.startsWith(
                "Son 6 variables (bits de estado y entradas): los mapas de Karnaugh se leen bien hasta 5."));
    }

    @Test
    void withOneFlipFlopPerStateNoExampleShowsMaps() throws CircuitFormatException {
        for (String exampleId : BundledExamples.stateMachineIds()) {
            EquationsStep step = assistant(exampleId, StateEncoding.ONE_HOT).equationsStep();
            assertThat(step.showsMaps()).as(exampleId).isFalse();
        }
    }
}
