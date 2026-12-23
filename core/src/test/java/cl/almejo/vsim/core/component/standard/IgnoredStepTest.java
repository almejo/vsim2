package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.IgnoredStepCheck;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ParameterKind;
import cl.almejo.vsim.core.component.ParameterProblemException;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.simulation.FlatCircuit;
import cl.almejo.vsim.core.simulation.FlatComponent;
import cl.almejo.vsim.core.simulation.FlatNet;
import cl.almejo.vsim.core.simulation.FlatPinRef;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Every standard part that ignores a clock step does the same with and without it, for every choice it offers. */
class IgnoredStepTest {

    private record Part(ComponentType type, Map<String, Object> parameters) {
    }

    /** Each type with its defaults and with each value of each choice and each switch of its parameters. */
    private static List<Part> partsThatIgnoreAStep() {
        List<Part> parts = new ArrayList<>();
        for (ComponentType type : StandardComponentTypes.registry().all()) {
            List<Map<String, Object>> variants = new ArrayList<>(List.of(Map.of()));
            for (ParameterSpec parameter : type.parameters()) {
                if (parameter.kind() == ParameterKind.CHOICE) {
                    parameter.choices().forEach(choice -> variants.add(Map.of(parameter.name(), choice)));
                } else if (parameter.kind() == ParameterKind.BOOLEAN) {
                    variants.add(Map.of(parameter.name(), !(Boolean) parameter.defaultValue()));
                }
            }
            variants.stream().flatMap(variant -> resolved(type, variant).stream())
                    .filter(parameters -> IgnoredStepCheck.ignoresSomething(type, parameters))
                    .forEach(parameters -> parts.add(new Part(type, parameters)));
        }
        return parts;
    }

    /** The parameters of {@code type} with {@code variant}; empty when it does not go with the defaults. */
    private static Optional<Map<String, Object>> resolved(ComponentType type, Map<String, Object> variant) {
        try {
            return Optional.of(type.resolveParameters(variant));
        } catch (ParameterProblemException exception) {
            return Optional.empty();
        }
    }

    @TestFactory
    Stream<DynamicTest> thePartDoesTheSameWithoutTheStep() {
        return partsThatIgnoreAStep().stream().map(part -> DynamicTest.dynamicTest(
                part.type().id() + " " + part.parameters(), () -> {
                    for (long seed = 1; seed <= 3; seed++) {
                        IgnoredStepCheck.assertIgnoredStepsChangeNothing(part.type(), part.parameters(), seed);
                    }
                }));
    }

    /** A register that loads on the rise, with its clock on {@code clockSource} and CLR on {@code clearSource}. */
    private static FlatCircuit register(String clockSource, String clearSource) {
        ComponentType input = StandardComponentTypes.registry().require(StandardComponentTypes.INPUT_PIN);
        Map<String, Object> parameters = Map.of("width", 1, StandardComponentTypes.TRIGGER, StandardParameters.RISING);
        List<FlatComponent> components = new ArrayList<>();
        List<FlatNet> nets = new ArrayList<>();
        components.add(new FlatComponent("register", StandardComponentTypes.registry()
                .require(StandardComponentTypes.REGISTER).specializedFor(parameters), parameters));
        for (String source : List.of("data", "first", "second")) {
            components.add(new FlatComponent(source, input, Map.of()));
            List<FlatPinRef> pins = new ArrayList<>(List.of(new FlatPinRef(source, 0)));
            if (source.equals("data")) {
                pins.add(new FlatPinRef("register", RegisterBehavior.DATA));
            }
            if (source.equals(clockSource)) {
                pins.add(new FlatPinRef("register", RegisterBehavior.CLOCK));
            }
            if (source.equals(clearSource)) {
                pins.add(new FlatPinRef("register", RegisterBehavior.CLEAR));
            }
            nets.add(new FlatNet(source, pins, 1, false, List.of()));
        }
        nets.add(new FlatNet("output", List.of(new FlatPinRef("register", RegisterBehavior.OUTPUT)), 1, false,
                List.of()));
        return new FlatCircuit(components, nets);
    }

    private static Value after(SimulationEngine engine, String source, Value value) {
        engine.setInput(source, value);
        engine.advance(100);
        return engine.netValue("output");
    }

    @Test
    void aClockMovedToAnotherWireAfterAnIgnoredFallStillGivesItsNextRise() {
        SimulationEngine engine = new SimulationEngine();
        engine.update(register("first", "none"));
        after(engine, "data", Value.ZERO);
        after(engine, "second", Value.ZERO);
        after(engine, "first", Value.ZERO);
        after(engine, "first", Value.ONE);
        after(engine, "first", Value.ZERO);
        after(engine, "data", Value.ONE);

        engine.update(register("second", "none"));
        engine.advance(100);
        assertThat(engine.netValue("output")).as("from 0 to 0: no edge").isEqualTo(Value.ZERO);
        assertThat(after(engine, "second", Value.ONE)).isEqualTo(Value.ONE);
        after(engine, "second", Value.ZERO);
        after(engine, "data", Value.ZERO);
        engine.update(register("first", "none"));
        assertThat(after(engine, "first", Value.HIGH_IMPEDANCE)).isEqualTo(Value.ONE);
        assertThat(after(engine, "first", Value.ONE)).as("from Z: no edge").isEqualTo(Value.ONE);
    }

    @Test
    void aClockThatIsAlsoTheClearIsHeardByTheClearInBothSteps() {
        SimulationEngine engine = new SimulationEngine();
        engine.update(register("first", "none"));
        after(engine, "data", Value.ONE);
        after(engine, "first", Value.ZERO);
        assertThat(after(engine, "first", Value.ONE)).isEqualTo(Value.ONE);
        after(engine, "first", Value.ZERO);

        engine.update(register("first", "first"));
        assertThat(after(engine, "first", Value.ONE)).as("CLR wins").isEqualTo(Value.ZERO);
        assertThat(after(engine, "first", Value.ZERO)).isEqualTo(Value.ZERO);
        engine.update(register("first", "none"));
        assertThat(after(engine, "first", Value.ONE)).as("the next rise loads").isEqualTo(Value.ONE);
    }

    @Test
    void thePartsThatIgnoreAStepAreTheOnesThatOnlyActOnAnEdge() {
        assertThat(partsThatIgnoreAStep().stream().map(part -> part.type().id()).distinct())
                .contains(StandardComponentTypes.REGISTER, StandardComponentTypes.COUNTER,
                        StandardComponentTypes.FLIP_FLOP_DATA, StandardComponentTypes.PIXEL_SCREEN)
                .doesNotContain(StandardComponentTypes.RAM);
        assertThat(partsThatIgnoreAStep()).noneMatch(part -> StandardComponentTypes.TRIGGER_HIGH
                .equals(part.parameters().get(StandardComponentTypes.TRIGGER)));
    }
}
