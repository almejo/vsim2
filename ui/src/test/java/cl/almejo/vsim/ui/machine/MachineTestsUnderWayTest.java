package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.machine.MachineDraft;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.app.OpenDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What the AI's host asks before it changes a machine (hito 7): which machines of a circuit are being tested now. */
class MachineTestsUnderWayTest {

    private final OpenDocument circuit = OpenDocument.createEmpty(StandardComponentTypes.registry());

    @AfterEach
    void close() {
        circuit.close();
    }

    @Test
    void aMachineIsUnderTestFromTheBeginningOfItsTestUntilItsEnd() {
        assertThat(MachineTestsUnderWay.machinesUnderTest(circuit)).isEmpty();

        MachineTestUnderWay test = MachineTestUnderWay.begin(circuit, "detector",
                new MachineDraft(StateMachine.initial()));

        assertThat(MachineTestsUnderWay.machinesUnderTest(circuit)).containsExactly("detector");
        test.end();
        assertThat(MachineTestsUnderWay.machinesUnderTest(circuit)).isEmpty();
    }
}
