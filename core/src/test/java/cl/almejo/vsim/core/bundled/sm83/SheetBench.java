package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.value.Value;
import java.util.Map;

/** One sheet on its own engine: its inputs are set by signal, and CLK by hand. */
final class SheetBench {

    private static final int HALF_MASK = (1 << MicroField.HALF_WIDTH) - 1;

    private final ExampleSimulation simulation;
    private long longestSettling;

    SheetBench(CircuitBuilder body) {
        simulation = new ExampleSimulation(body, Map.of());
        settle();
    }

    void set(Net net, long value) {
        simulation.setInput(net.text(), Value.of(net.width(), value));
    }

    /** Leaves the input of {@code net} floating. */
    void disconnect(Net net) {
        simulation.setInput(net.text(), new Value(net.width(), 0, Value.maskFor(net.width()), false));
    }

    /** Both halves of the word of {@code row}. */
    void set(MicroRow row) {
        long word = row.encode();
        set(Net.COMPUTE, word & HALF_MASK);
        set(Net.STORE, word >>> MicroField.HALF_WIDTH);
    }

    /** The sheet as a component, placed alone, with everything it is made of. */
    static void place(DefinitionBundle bundle) {
        CircuitBuilder builder = new CircuitBuilder("prueba");
        bundle.all().forEach(builder::define);
        builder.placeByBox(SubcircuitTypes.typeIdOf(bundle.root().id()), 0, 0, Rotation.R0, Map.of(), "hoja");
        new ExampleSimulation(builder, Map.of()).settle();
    }

    /** Runs until nothing is pending. */
    void settle() {
        long start = simulation.engine().now();
        simulation.settle();
        longestSettling = Math.max(longestSettling, simulation.engine().now() - start);
    }

    /** One rising edge of CLK, and CLK back to 0. */
    void edge() {
        set(Net.CLK, 1);
        settle();
        set(Net.CLK, 0);
        settle();
    }

    int get(Net net) {
        Value value = simulation.outputPin(net.text());
        assertThat(value.isFullyDefined()).as("%s is defined: %s", net.text(), value).isTrue();
        return (int) value.bits();
    }

    /** The most simulation units from a change of the inputs to quiet. */
    long longestSettling() {
        return longestSettling;
    }
}
