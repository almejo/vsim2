package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleSimulation;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;
import java.util.HashMap;
import java.util.Map;

/**
 * One sheet without a clock on its own engine, driven by the names of its pins, quick enough for many thousands of
 * inputs: it changes only the inputs that differ and reads the outputs' nets, not whole snapshots.
 */
final class SheetBench {

    private static final long LONGEST_SETTLING = 1_000;

    private final SimulationEngine engine;
    private final Map<String, Component> inputs = new HashMap<>();
    private final Map<String, Long> driven = new HashMap<>();
    private final Map<String, String> outputNets = new HashMap<>();
    private long worstSettling;

    SheetBench(CircuitBuilder body) {
        CircuitDocument document = body.document();
        engine = new ExampleSimulation(body, Map.of()).settle().engine();
        for (Component component : document.components()) {
            if (component.typeId().equals(StandardComponentTypes.INPUT_PIN)) {
                inputs.put(component.label(), component);
            }
        }
        for (Net net : new NetlistCompiler(body.registry()).compile(document).nets()) {
            for (PinRef pin : net.pins()) {
                document.component(pin.componentId())
                        .filter(component -> component.typeId().equals(StandardComponentTypes.OUTPUT_PIN))
                        .ifPresent(component -> outputNets.put(component.label(), net.id().value()));
            }
        }
    }

    SheetBench set(String pin, long value) {
        if (!Long.valueOf(value).equals(driven.put(pin, value))) {
            Component component = inputs.get(pin);
            int width = (Integer) component.parameters().get(StandardComponentTypes.WIDTH);
            engine.setInput(component.id().value(), Value.of(width, value));
        }
        return this;
    }

    /** Runs until nothing is pending and keeps the longest time that took. */
    void settle() {
        long start = engine.now();
        while (engine.nextEventTime().isPresent()) {
            engine.runUntil(engine.nextEventTime().getAsLong());
            assertThat(engine.now() - start).as("settles").isLessThan(LONGEST_SETTLING);
        }
        worstSettling = Math.max(worstSettling, engine.now() - start);
    }

    /** What the output shows, or -1 while some bit is undefined. */
    long output(String pin) {
        Value value = engine.netValue(outputNets.get(pin));
        return value.isFullyDefined() ? value.bits() : -1;
    }

    /** The longest time from a change of the inputs to quiet, in simulation units. */
    long worstSettling() {
        return worstSettling;
    }
}
