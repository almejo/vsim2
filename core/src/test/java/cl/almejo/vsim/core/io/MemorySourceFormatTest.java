package cl.almejo.vsim.core.io;

import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The name of the file a memory was loaded from, and how it was read, travel through a circuit file. */
class MemorySourceFormatTest {

    @Test
    void theSourceNameAndFormatSurviveSavingAndOpening() throws CircuitFormatException {
        CircuitFormat format = new CircuitFormat(StandardComponentTypes.registry());
        CircuitDocument document = new CircuitDocument();
        document.add(new Component(document.newComponentId(), StandardComponentTypes.ROM, GridPoint.ORIGIN,
                Rotation.R0, Map.of(MemoryTypes.SOURCE, "cartucho.gb", MemoryTypes.SOURCE_FORMAT,
                MemoryTypes.SOURCE_FORMAT_BINARY), ""));

        Component reopened = format.read(format.write(document)).components().getFirst();

        assertThat(reopened.parameters()).containsEntry(MemoryTypes.SOURCE, "cartucho.gb")
                .containsEntry(MemoryTypes.SOURCE_FORMAT, MemoryTypes.SOURCE_FORMAT_BINARY);
    }
}
