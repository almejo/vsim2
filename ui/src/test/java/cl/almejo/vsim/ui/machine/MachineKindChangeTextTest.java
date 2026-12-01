package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineKindChange;
import cl.almejo.vsim.core.machine.MachineKindChange.Direction;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What the preview of «⇄ Pasar a Mealy» and «⇄ Pasar a Moore» says (flow E of the machine mockup). */
class MachineKindChangeTextTest {

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    @Test
    void towardMealyTheDetectorsS2JoinsS1AndTheOutputComesAnEdgeEarlier() {
        KindChangePreview preview = MachineKindChange.toMealy(MachineFixtures.detector());

        assertThat(MachineKindChangeText.lines(preview))
                .anyMatch(line -> line.contains("S2") && line.contains("S1") && line.contains("se junta"))
                .anyMatch(line -> line.contains("Z") && line.contains("un flanco antes"));
        assertThat(MachineKindChangeText.timing(Direction.TO_MEALY)).contains("sin esperar el flanco");
    }

    @Test
    void towardMealyTheInitialStatesOutputAtOneIsToldAndTheStayArrowToo() {
        StateMachine detector = MachineFixtures.detector();
        // S0 shows Z and has no «otherwise» arrow: it stays when x is 0
        StateMachine staying = detector.withTransitions(detector.transitions().stream()
                .filter(transition -> !transition.id().equals("t6")).toList());
        KindChangePreview preview = MachineKindChange.toMealy(staying
                .withState("s0", state -> state.withOutputs(List.of(new OutputAssignment("Z", true)))));

        assertThat(MachineKindChangeText.lines(preview))
                .anyMatch(line -> line.contains("S0") && line.contains("Z=1") && line.contains("primer flanco"))
                .anyMatch(line -> line.contains("flecha") && line.contains("de lo contrario"));
    }

    @Test
    void towardMooreTheStateThatSplitsIsNamedAndTheOutputComesAnEdgeLater() {
        KindChangePreview mealy = MachineKindChange.toMealy(MachineFixtures.detector());
        KindChangePreview back = MachineKindChange.toMoore(mealy.result());

        assertThat(MachineKindChangeText.lines(back))
                .anyMatch(line -> line.contains("S1") && line.contains("se separa"))
                .anyMatch(line -> line.contains("Z") && line.contains("un flanco después"));
        assertThat(MachineKindChangeText.timing(Direction.TO_MOORE)).contains("un flanco después");
    }

    @Test
    void whenNothingJoinsOrSplitsItSaysSo() {
        KindChangePreview preview = MachineKindChange.toMoore(MachineFixtures.detector());

        assertThat(preview.changes()).isFalse();
        assertThat(MachineKindChangeText.lines(preview)).isNotEmpty();
    }
}
