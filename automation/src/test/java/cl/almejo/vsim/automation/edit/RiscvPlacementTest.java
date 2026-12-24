package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.edit.EditOperation.PlacePart;
import cl.almejo.vsim.core.component.standard.RiscvCoreTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** The AI places a «CPU RISC-V» with its parameters, like any other part. */
class RiscvPlacementTest {

    private final FakeCircuitHost host = new FakeCircuitHost();

    @Test
    void theAiPlacesTheProcessorWithItsStartAddress() {
        FakeCircuitHost.Circuit circuit = host.open("circuit-1");
        EditService service = new EditService(host, new CopyOnWriteArrayList<>(), Duration.ofSeconds(5),
                Runnable::run);

        service.edit(new EditRequest(new DocumentId("circuit-1"), circuit.version(), "op-1", Optional.empty(),
                List.of(new PlacePart(Optional.empty(), StandardComponentTypes.RISCV_CORE, 10, 10, Rotation.R0,
                        Map.of(RiscvCoreTypes.START_ADDRESS, "80000000"), "cpu")), false));

        Component placed = circuit.document().components().getFirst();
        assertThat(placed.typeId()).isEqualTo(StandardComponentTypes.RISCV_CORE);
        assertThat(placed.parameters()).containsEntry(RiscvCoreTypes.START_ADDRESS, "0x80000000");
    }
}
