package cl.almejo.vsim.core.io;

import cl.almejo.vsim.core.component.standard.RiscvCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RiscvCircuitFileTest {

    private final CircuitFormat format = new CircuitFormat(StandardComponentTypes.registry());

    @Test
    void aProcessorIsSavedAndOpenedWithItsParameters() throws CircuitFormatException {
        CircuitDocument document = new CircuitDocument();
        Map<String, Object> parameters = Map.of(RiscvCoreTypes.START_ADDRESS, "0x80000000",
                RiscvCoreTypes.UNANSWERED_READ, RiscvCoreTypes.ACCESS_FAULT, RiscvCoreTypes.SHOW_REGISTERS, false);
        document.add(new Component(document.newComponentId(), StandardComponentTypes.RISCV_CORE,
                new GridPoint(3, 5), Rotation.R90, parameters, "cpu"));

        String written = format.write(document);
        Component opened = format.read(written).components().iterator().next();

        assertThat(opened.typeId()).isEqualTo(StandardComponentTypes.RISCV_CORE);
        assertThat(opened.parameters()).containsAllEntriesOf(parameters);
        String again = format.write(format.read(written));
        assertThat(format.write(format.read(again))).isEqualTo(again);
    }
}
