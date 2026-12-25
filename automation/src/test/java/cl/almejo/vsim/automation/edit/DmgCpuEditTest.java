package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.edit.EditOperation.PlacePart;
import cl.almejo.vsim.automation.edit.EditOperation.SetParameters;
import cl.almejo.vsim.core.component.standard.DmgCpuTypes;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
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

/** The generic editing tools place the «DMG-CPU» and set its parameters, as with any other part. */
class DmgCpuEditTest {

    @Test
    void theChipIsPlacedAndItsParametersSet() {
        FakeCircuitHost host = new FakeCircuitHost();
        FakeCircuitHost.Circuit circuit = host.open("circuit-1");
        EditService service = new EditService(host, new CopyOnWriteArrayList<>(), Duration.ofSeconds(5),
                Runnable::run);
        service.edit(new EditRequest(new DocumentId("circuit-1"), circuit.version(), "op-1", Optional.empty(),
                List.of(new PlacePart(Optional.of("chip"), StandardComponentTypes.DMG_CPU, 0, 0, Rotation.R0,
                        Map.of(), "")), false));
        String id = circuit.document().components().getFirst().id().value();
        Map<String, Object> parameters = Map.of(DmgCpuTypes.FORM, "compact",
                GameBoyCoreTypes.UNANSWERED_READ, GameBoyCoreTypes.STOP_AND_WARN);

        service.edit(new EditRequest(new DocumentId("circuit-1"), circuit.version(), "op-2", Optional.empty(),
                List.of(new SetParameters(id, parameters)), false));

        Component chip = circuit.document().components().getFirst();
        assertThat(chip.parameters()).containsAllEntriesOf(parameters);
    }
}
