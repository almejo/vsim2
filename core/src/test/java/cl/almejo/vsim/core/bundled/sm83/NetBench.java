package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.simulation.PauseNotice;
import cl.almejo.vsim.core.value.Value;
import java.util.Map;
import java.util.Optional;

/** One sheet alone on an engine, driven by its signals: the inputs by hand, the clock too. */
final class NetBench {

    /** More simulation times than any sheet needs to be quiet: past them, it oscillates. */
    private static final int MOST_TIMES = 500;

    private static final int HALF_MASK = (1 << MicroField.HALF_WIDTH) - 1;

    private final ExampleSimulation simulation;
    private long longestSettling;

    NetBench(CircuitBuilder body) {
        simulation = new ExampleSimulation(body, Map.of());
        settle();
    }

    ExampleSimulation simulation() {
        return simulation;
    }

    NetBench set(Net net, long number) {
        return set(net, Value.of(net.width(), number));
    }

    NetBench set(Net net, boolean bit) {
        return set(net, bit ? 1 : 0);
    }

    NetBench set(Net net, Value value) {
        simulation.setInput(net.text(), value);
        return this;
    }

    /** Both halves of the word of {@code row}. */
    NetBench set(MicroRow row) {
        long word = row.encode();
        return set(Net.COMPUTE, word & HALF_MASK).set(Net.STORE, word >>> MicroField.HALF_WIDTH);
    }

    NetBench release(Net net) {
        return set(net, Value.highImpedance(net.width()));
    }

    Value value(Net net) {
        return simulation.outputPin(net.text());
    }

    /** The number on an output, which has to be defined. */
    long number(Net net) {
        Value value = value(net);
        assertThat(value.isFullyDefined()).as("%s is defined: %s", net.text(), value).isTrue();
        return value.bits();
    }

    boolean isOn(Net net) {
        return number(net) == 1;
    }

    NetBench settle() {
        return settle(() -> { });
    }

    /** Runs until everything is quiet, with {@code look} after each time at which something happened. */
    NetBench settle(Runnable look) {
        long start = simulation.engine().now();
        for (int times = 0; simulation.engine().nextEventTime().isPresent(); times++) {
            assertThat(times).as("times until quiet").isLessThan(MOST_TIMES);
            simulation.runUntil(simulation.engine().nextEventTime().getAsLong());
            look.run();
        }
        longestSettling = Math.max(longestSettling, simulation.engine().now() - start);
        return this;
    }

    /** The rising edge, and everything quiet after it; CLK stays at 1 until {@link #fall}. */
    NetBench rise() {
        return set(Net.CLK, 1).settle();
    }

    NetBench fall() {
        return set(Net.CLK, 0).settle();
    }

    /** One rising edge of CLK, and CLK back to 0. */
    NetBench edge() {
        rise();
        return fall();
    }

    /** What RST does: at the edge and until CLK falls, CLR is 1. */
    NetBench clearAtEdge() {
        rise();
        set(Net.CLEAR, 1).settle();
        set(Net.CLK, 0).set(Net.CLEAR, 0);
        return settle();
    }

    Optional<PauseNotice> takePause() {
        return simulation.engine().takePauseRequest();
    }

    /** The most simulation units it took to be quiet after a change, so far. */
    long longestSettling() {
        return longestSettling;
    }

    /** The sheet as a component, placed alone, with everything it is made of. */
    static void place(DefinitionBundle bundle) {
        CircuitBuilder builder = new CircuitBuilder("test");
        bundle.all().forEach(builder::define);
        builder.placeByBox(SubcircuitTypes.typeIdOf(bundle.root().id()), 0, 0, Rotation.R0, Map.of(), "sheet");
        new ExampleSimulation(builder, Map.of()).settle();
    }
}
