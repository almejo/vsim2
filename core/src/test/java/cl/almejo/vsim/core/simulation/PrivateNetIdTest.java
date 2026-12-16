package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.TestComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.PinRef;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The private net the engine gives a pin no net lists (here, an empty netlist) is the id the netlist, the compiler and the UI use. */
class PrivateNetIdTest {

    @Test
    void theEngineKeepsAnUnwiredPinOnTheNetTheNetlistNamesForIt() {
        CircuitDocument document = new CircuitDocument();
        ElementId buffer = document.newComponentId();
        document.add(new Component(buffer, TestComponentTypes.BUFFER, new GridPoint(0, 0), Rotation.R0, Map.of(), ""));
        Netlist netlist = Netlist.EMPTY;
        SimulationEngine engine = new SimulationEngine();
        engine.update(new CircuitFlattener(TestComponentTypes.registry()).flatten(document, netlist));
        engine.advance(5);

        for (int pinIndex = 0; pinIndex < 2; pinIndex++) {
            String netId = netlist.netIdOf(new PinRef(buffer, pinIndex));
            assertThat(netId).isEqualTo("p:" + buffer.value() + "#" + pinIndex);
            assertThat(engine.snapshot().netValues()).as("pin %d", pinIndex).containsKey(netId);
        }
    }
}
