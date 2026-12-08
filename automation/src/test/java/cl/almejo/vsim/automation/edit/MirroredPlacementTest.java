package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.DocumentId;
import cl.almejo.vsim.automation.edit.EditOperation.PlacePart;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** The AI places a part mirrored inside its box; a request that never heard of mirroring places it unmirrored. */
class MirroredPlacementTest {

    private final FakeCircuitHost host = new FakeCircuitHost();
    private EditService service;
    private FakeCircuitHost.Circuit circuit;
    private int nextOperationId = 1;

    @BeforeEach
    void anEmptyCircuit() {
        circuit = host.open("circuit-1");
        service = new EditService(host, new CopyOnWriteArrayList<>(), Duration.ofSeconds(5), Runnable::run);
    }

    private EditReceipt edit(EditOperation operation) {
        return service.edit(new EditRequest(new DocumentId("circuit-1"), circuit.version(), "op-" + nextOperationId++,
                Optional.empty(), List.of(operation), false));
    }

    private GridPoint pinOf(Component component, int index) {
        return circuit.registry().typeOf(component).pinLocation(component, index);
    }

    @Test
    void aMirroredFlipFlopIsPlacedMirroredWithItsPinsWhereTheMirrorPutsThem() {
        edit(new PlacePart(Optional.empty(), StandardComponentTypes.FLIP_FLOP_DATA, 10, 10, Rotation.R0, Map.of(),
                "", true));

        Component placed = circuit.document().components().getFirst();
        assertThat(placed.mirrored()).isTrue();
        assertThat(pinOf(placed, 0)).isEqualTo(new GridPoint(14, 12));
        assertThat(pinOf(placed, 1)).isEqualTo(new GridPoint(10, 12));
    }

    @Test
    void aTerminalAskedForMirroredIsPlacedUnmirroredAndTheReceiptSaysSo() {
        EditReceipt receipt = edit(new PlacePart(Optional.empty(), StandardComponentTypes.TERMINAL, 10, 10, Rotation.R90, Map.of(),
                "", true));

        Component placed = circuit.document().components().getFirst();
        assertThat(placed.mirrored()).isFalse();
        assertThat(placed.rotation()).isEqualTo(Rotation.R90);
        assertThat(receipt.warnings()).singleElement().asString().contains("terminal").contains("mirrored");
    }

    @Test
    void aRequestWithoutTheFieldPlacesItUnmirrored() {
        edit(new PlacePart(Optional.empty(), StandardComponentTypes.FLIP_FLOP_DATA, 10, 10, Rotation.R0, Map.of(),
                ""));

        Component placed = circuit.document().components().getFirst();
        assertThat(placed.mirrored()).isFalse();
        assertThat(pinOf(placed, 0)).isEqualTo(new GridPoint(10, 12));
    }
}
