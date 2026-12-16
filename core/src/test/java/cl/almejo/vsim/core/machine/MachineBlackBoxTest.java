package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionPin;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The black box of a component: pins on every side of its box (one of them a bus) driven and read by name. */
class MachineBlackBoxTest {

    private static final int BUS_WIDTH = 4;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    /** The pin of {@code typeId} part {@code id} at {@code origin}, where its pin 0 is. */
    private GridPoint pinOf(String typeId, ElementId id, GridPoint origin, Map<String, Object> parameters) {
        ComponentType type = registry.require(typeId);
        Component part = type.newComponent(id, origin, Rotation.R0, parameters, "");
        return type.pinLocation(part, 0);
    }

    /**
     * A box of 10 x 10 whose body joins every input pin part straight to an output pin part: a (left) to q (right),
     * the bus d (top) to p (bottom), u (bottom) to v (top) and c (right) to w (left).
     */
    private ComponentDefinition passThrough() {
        String[][] pairs = {{"a", "q"}, {"d", "p"}, {"u", "v"}, {"c", "w"}};
        int[][] inputPositions = {{0, 2}, {4, 0}, {7, 10}, {10, 7}};
        int[][] outputPositions = {{10, 2}, {4, 10}, {7, 0}, {0, 7}};
        List<Component> components = new ArrayList<>();
        List<Wire> wires = new ArrayList<>();
        List<DefinitionPin> pinout = new ArrayList<>();
        for (int index = 0; index < pairs.length; index++) {
            int width = "d".equals(pairs[index][0]) ? BUS_WIDTH : 1;
            Map<String, Object> parameters = Map.of(InterfacePins.WIDTH, width);
            ElementId input = new ElementId("source-" + index);
            ElementId output = new ElementId("sink-" + index);
            GridPoint inputOrigin = new GridPoint(0, 4 * index);
            GridPoint outputOrigin = new GridPoint(20, 4 * index);
            components.add(registry.require(InterfacePins.INPUT_PIN)
                    .newComponent(input, inputOrigin, Rotation.R0, parameters, ""));
            components.add(registry.require(InterfacePins.OUTPUT_PIN)
                    .newComponent(output, outputOrigin, Rotation.R0, parameters, ""));
            wires.add(new Wire(new ElementId("link-" + index), pinOf(InterfacePins.INPUT_PIN, input, inputOrigin,
                    parameters), pinOf(InterfacePins.OUTPUT_PIN, output, outputOrigin, parameters)));
            pinout.add(new DefinitionPin(new PinSpec(pairs[index][0],
                    new GridPoint(inputPositions[index][0], inputPositions[index][1]), PinDirection.INPUT, width),
                    input));
            pinout.add(new DefinitionPin(new PinSpec(pairs[index][1],
                    new GridPoint(outputPositions[index][0], outputPositions[index][1]), PinDirection.OUTPUT, width),
                    output));
        }
        return new ComponentDefinition("pass-through", "Pass through", "", new GridSize(10, 10), pinout,
                new CircuitFragment(components, wires, List.of()));
    }

    @Test
    void aComponentWithPinsOnItsFourSidesIsDrivenAndReadByName() {
        MachineBlackBox box = MachineBlackBox.of(registry, new CircuitDocument(), passThrough());
        MachineBlackBox.Run run = box.start();

        assertThat(run.hasInput("a")).isTrue();
        assertThat(run.hasInput("q")).as("an output is no input").isFalse();
        assertThat(run.width("d")).isEqualTo(BUS_WIDTH);
        assertThat(run.width("p")).isEqualTo(BUS_WIDTH);
        run.set("a", Value.ONE);
        run.set("d", Value.of(BUS_WIDTH, 0b1010));
        run.set("u", Value.ZERO);
        run.set("c", Value.ONE);
        run.engine().advance(20);

        assertThat(run.value("q")).isEqualTo(Value.ONE);
        assertThat(run.value("p")).isEqualTo(Value.of(BUS_WIDTH, 0b1010));
        assertThat(run.value("v")).isEqualTo(Value.ZERO);
        assertThat(run.value("w")).isEqualTo(Value.ONE);

        run.set("a", Value.ZERO);
        run.set("d", Value.of(BUS_WIDTH, 0b0101));
        run.engine().advance(20);

        assertThat(run.value("q")).isEqualTo(Value.ZERO);
        assertThat(run.value("p")).isEqualTo(Value.of(BUS_WIDTH, 0b0101));
    }
}
