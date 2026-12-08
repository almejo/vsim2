package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.logic.GateCost;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.machine.MachineBody;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step 5 of «Convertir a circuito»: the user component built from a machine and the check that it does what the
 * machine does, from RST and from power-on.
 */
class ConvertedCircuitTest {

    private static final ComponentTypeRegistry REGISTRY = StandardComponentTypes.registry();

    @Test
    void theComponentHasExactlyTheMachinesPinsInAFrameTitledWithItsName() {
        StateMachine detector = ConversionMachines.detector();

        DefinitionBundle bundle = build(detector, ConversionOptions.DEFAULTS);

        ComponentDefinition definition = bundle.root();
        MachineBody body = MachineBody.of(detector);
        assertThat(definition.id()).isEqualTo("detector-11-circuito");
        assertThat(definition.name()).isEqualTo("Detector 11 · circuito");
        assertThat(definition.pinout()).isEqualTo(body.pinout());
        assertThat(definition.size()).isEqualTo(body.size());
        assertThat(definition.machine()).isEmpty();
        assertThat(bundle.dependencies()).isEmpty();
        assertThat(definition.body().frames()).singleElement()
                .satisfies(frame -> assertThat(frame.title()).isEqualTo("Detector 11"));
        assertThat(flipFlops(definition)).hasSize(2).allSatisfy(flipFlop -> assertThat(
                flipFlop.parameters()).containsEntry(StandardComponentTypes.CLEAR_AND_PRESET, true));
        assertThat(flipFlops(definition)).extracting(Component::label).containsExactly("Q1", "Q0");
    }

    @Test
    void theDetectorsCircuitDoesWhatTheMachineDoesWithEveryCodeAndFlipFlop() {
        StateMachine detector = ConversionMachines.detector();

        ConversionCheck check = MachineConversion.verify(detector, build(detector, ConversionOptions.DEFAULTS),
                REGISTRY);

        assertThat(check.statesChecked()).isEqualTo(3);
        assertThat(check.combinations()).isEqualTo(6);
        assertEveryOptionWorks(detector);
    }

    @Test
    void rstGoesToTheClearOfEveryFlipFlopAndNoPresetIsWired() {
        for (StateEncoding encoding : StateEncoding.values()) {
            ComponentDefinition definition = build(ConversionMachines.detector(),
                    ConversionOptions.DEFAULTS.withEncoding(encoding)).root();

            for (Component flipFlop : flipFlops(definition)) {
                assertThat(wired(definition, flipFlop, SequentialTypes.CLEAR_PIN)).as("%s CLR", encoding).isTrue();
                assertThat(wired(definition, flipFlop, SequentialTypes.PRESET_PIN)).as("%s PRE", encoding).isFalse();
            }
        }
    }

    @Test
    void everyCodeStartsInTheInitialStateWhenSwitchedOnWithoutRst() {
        // The bus machine's P gives Y: a circuit with no state on at power-on shows Y = 0 at once.
        StateMachine bus = ConversionMachines.bus();

        ConversionCheck check = MachineConversion.verify(bus,
                build(bus, ConversionOptions.DEFAULTS.withEncoding(StateEncoding.ONE_HOT)), REGISTRY);

        assertThat(check.passed()).as("%s", check).isTrue();
        assertThat(check.fromPowerOn()).as("checked from power-on too").isTrue();
    }

    @Test
    void anInputNamedLikeABitOfTheOutputBusGetsItsOwnColumnAndTheCircuitStillWorks() {
        // inputs a, out1 and outputs Y, W, both sides as a bus: output bit 1 would be the column «out1» too
        StateMachine bus = ConversionMachines.bus();
        StateMachine clashing = new StateMachine(bus.states(), List.of(
                new MachineTransition("t1", "p", "r", "a·out1'", List.of()),
                new MachineTransition("t2", "r", "p", "out1", List.of(new OutputAssignment("W", true)))),
                Optional.of("p"), List.of("a", "out1"), List.of("Y", "W"), true, true, StateMachine.EDGE_FALLING,
                List.of());

        List<String> columns = new ArrayList<>();
        ConversionColumns.inputBits(clashing).forEach(bit -> columns.add(bit.column().toLowerCase(Locale.ROOT)));
        ConversionColumns.outputBits(clashing).forEach(bit -> columns.add(bit.column().toLowerCase(Locale.ROOT)));
        assertThat(columns).doesNotHaveDuplicates();
        ConversionCheck check = MachineConversion.verify(clashing, build(clashing, ConversionOptions.DEFAULTS),
                REGISTRY);
        assertThat(check.passed()).as("%s", check).isTrue();
    }

    @Test
    void aWrongNextStateShowsAsAWrongOutputOnTheWay() {
        StateMachine detector = ConversionMachines.detector();
        DefinitionBundle bundle = build(detector, ConversionOptions.DEFAULTS);
        StateMachine backToS1 = detector.withTransition("t4", arrow -> new MachineTransition(arrow.id(),
                arrow.fromId(), "s1", arrow.condition(), arrow.outputs()));

        ConversionCheck check = MachineConversion.verify(backToS1, bundle, REGISTRY);

        assertThat(check.passed()).isFalse();
        assertThat(check.mismatch().orElseThrow().output()).isEqualTo("Z");
    }

    @Test
    void aCircuitBuiltForTheOtherClockEdgeFailsTheCheck() {
        StateMachine falling = ConversionMachines.detector();
        StateMachine rising = falling.withEdge(StateMachine.EDGE_RISING);
        for (StateEncoding encoding : StateEncoding.values()) {
            ConversionOptions options = ConversionOptions.DEFAULTS.withEncoding(encoding);

            assertThat(MachineConversion.verify(rising, build(falling, options), REGISTRY).passed())
                    .as("a falling-edge circuit checked as a rising-edge machine, " + encoding).isFalse();
            assertThat(MachineConversion.verify(falling, build(rising, options), REGISTRY).passed())
                    .as("a rising-edge circuit checked as a falling-edge machine, " + encoding).isFalse();
        }
    }

    @Test
    void aCircuitThatReadsAnInputNoConditionReadsFailsTheCheck() {
        StateMachine withUnusedInput = ConversionMachines.detector().withPinNames(List.of("x", "y"), List.of("Z"));
        List<MachineTransition> arrows = new ArrayList<>(withUnusedInput.withTransition("t1",
                arrow -> new MachineTransition(arrow.id(), arrow.fromId(), arrow.toId(), "x·y'", arrow.outputs()))
                .transitions());
        arrows.add(new MachineTransition("t9", "s0", "s2", "x·y", List.of()));
        StateMachine readingIt = withUnusedInput.withTransitions(arrows);

        ConversionCheck check = MachineConversion.verify(withUnusedInput, build(readingIt, ConversionOptions.DEFAULTS),
                REGISTRY);

        assertThat(check.passed()).as("%s", check).isFalse();
        assertThat(MachineConversion.verify(withUnusedInput, build(withUnusedInput, ConversionOptions.DEFAULTS),
                REGISTRY).passed()).isTrue();
    }

    @Test
    void aComponentWithOtherPinsCannotBeChecked() {
        DefinitionBundle detectorCircuit = build(ConversionMachines.detector(), ConversionOptions.DEFAULTS);

        ConversionCheck check = MachineConversion.verify(ConversionMachines.bus(), detectorCircuit, REGISTRY);

        assertThat(check.evaluated()).isFalse();
        assertThat(check.passed()).isFalse();
    }

    @Test
    void aCounterWithoutInputsWorksWithEveryCodeAndFlipFlop() {
        assertEveryOptionWorks(ConversionMachines.counter());
    }

    @Test
    void aMealyMachineOnTheRisingEdgeGivesItsOutputBeforeTheEdge() {
        assertEveryOptionWorks(ConversionMachines.mealy());
        assertThat(build(ConversionMachines.mealy(), ConversionOptions.DEFAULTS).root().body().components())
                .anySatisfy(component -> assertThat(GateCost.family(component.typeId(), component.parameters()))
                        .contains("NOT"));
    }

    @Test
    void aBusMachineKeepsItsBusPinsAndBitOrder() {
        StateMachine bus = ConversionMachines.bus();

        DefinitionBundle bundle = build(bus, ConversionOptions.DEFAULTS);

        assertThat(bundle.root().pinout()).isEqualTo(MachineBody.of(bus).pinout());
        assertEveryOptionWorks(bus);
    }

    @Test
    void aMachineWhoseInitialStateIsNotFirstWithAnUnreachableStateStillMatches() {
        assertEveryOptionWorks(ConversionMachines.initialNotFirst());
    }

    @Test
    void theBundledExampleMachinesWorkWithEveryCodeAndFlipFlop() throws CircuitFormatException {
        List<StateMachine> machines = new ArrayList<>();
        for (String id : BundledExamples.stateMachineIds()) {
            BundledExamples.open(id, REGISTRY).definitions().stream()
                    .flatMap(definition -> definition.machine().stream()).forEach(machines::add);
        }

        assertThat(machines).hasSizeGreaterThanOrEqualTo(2);
        machines.forEach(ConvertedCircuitTest::assertEveryOptionWorks);
    }

    @Test
    void theCheckNamesTheStateInputsAndOutputWhereTheCircuitDiffers() {
        StateMachine detector = ConversionMachines.detector();
        DefinitionBundle bundle = build(detector, ConversionOptions.DEFAULTS);
        StateMachine otherOutput = detector.withState("s1",
                state -> state.withOutputs(List.of(new OutputAssignment("Z", true))));

        ConversionCheck check = MachineConversion.verify(otherOutput, bundle, REGISTRY);

        assertThat(check.passed()).isFalse();
        ConversionCheck.Mismatch mismatch = check.mismatch().orElseThrow();
        assertThat(mismatch.stateId()).isEqualTo("s1");
        assertThat(mismatch.output()).isEqualTo("Z");
        assertThat(mismatch.expected()).isTrue();
        assertThat(mismatch.inputs()).containsOnlyKeys("x");
    }

    @Test
    void aCircuitThatResetsToAnotherStateFailsRightAfterTheReset() {
        StateMachine detector = ConversionMachines.detector();
        DefinitionBundle bundle = build(detector.withInitialStateId(Optional.of("s2")), ConversionOptions.DEFAULTS);

        ConversionCheck check = MachineConversion.verify(detector, bundle, REGISTRY);

        assertThat(check.passed()).isFalse();
        assertThat(check.mismatch().orElseThrow().afterReset()).isTrue();
    }

    @Test
    void theBuiltGatesAreWhatTheCostsSaid() {
        for (StateMachine machine : List.of(ConversionMachines.detector(), ConversionMachines.mealy(),
                ConversionMachines.bus())) {
            Map<StateEncoding, ConversionCost> costs = MachineConversion.costs(machine, FlipFlopKind.D,
                    GeneratorOptions.GateStyle.AND_OR_NOT);
            for (StateEncoding encoding : StateEncoding.values()) {
                DefinitionBundle bundle = build(machine, ConversionOptions.DEFAULTS.withEncoding(encoding));
                assertThat(gateCount(bundle.root())).as("%s %s", machine.states(), encoding)
                        .isEqualTo(costs.get(encoding).gates().orElseThrow().gateCount());
            }
        }
    }

    @Test
    void noTwoPartsOfTheCircuitOverlap() {
        for (StateEncoding encoding : StateEncoding.values()) {
            for (FlipFlopKind kind : FlipFlopKind.values()) {
                ComponentDefinition definition = build(ConversionMachines.bus(),
                        new ConversionOptions(encoding, kind, GeneratorOptions.DEFAULTS)).root();
                List<Bounds> boxes = definition.body().components().stream()
                        .map(component -> REGISTRY.typeOf(component).bounds(component)).toList();
                for (int first = 0; first < boxes.size(); first++) {
                    for (int second = first + 1; second < boxes.size(); second++) {
                        assertThat(boxes.get(first).intersects(boxes.get(second)))
                                .as("%s %s: %s and %s", encoding, kind, definition.body().components().get(first),
                                        definition.body().components().get(second))
                                .isFalse();
                    }
                }
            }
        }
    }

    @Test
    void aBigMachineWithOneFlipFlopPerStateIsBuiltAndChecked() {
        StateMachine big = ConversionMachines.ring(64, 5);

        DefinitionBundle bundle = build(big, ConversionOptions.DEFAULTS.withEncoding(StateEncoding.ONE_HOT));
        ConversionCheck check = MachineConversion.verify(big, bundle, REGISTRY);

        assertThat(flipFlops(bundle.root())).hasSize(64);
        assertThat(check.passed()).as("%s", check).isTrue();
        assertThat(check.statesChecked()).isEqualTo(64);
    }

    private static void assertEveryOptionWorks(StateMachine machine) {
        for (StateEncoding encoding : StateEncoding.values()) {
            for (FlipFlopKind kind : FlipFlopKind.values()) {
                for (GeneratorOptions.GateStyle style : GeneratorOptions.GateStyle.values()) {
                    ConversionOptions options = new ConversionOptions(encoding, kind, new GeneratorOptions(style,
                            GeneratorOptions.DEFAULTS.form(), true));
                    ConversionCheck check = MachineConversion.verify(machine, build(machine, options), REGISTRY);
                    assertThat(check.passed()).as("%s %s %s: %s", encoding, kind, style, check).isTrue();
                    assertThat(check.exhaustive()).isTrue();
                }
            }
        }
    }

    /** Whether a wire ends on {@code flipFlop}'s pin {@code pinName}. */
    private static boolean wired(ComponentDefinition definition, Component flipFlop, String pinName) {
        ComponentType type = REGISTRY.typeOf(flipFlop);
        GridPoint point = type.pinLocation(flipFlop, type.pinIndexOf(pinName).orElseThrow());
        return definition.body().wires().stream()
                .anyMatch(wire -> wire.start().equals(point) || wire.end().equals(point));
    }

    private static DefinitionBundle build(StateMachine machine, ConversionOptions options) {
        ConversionPlan plan = MachineConversion.plan(machine, options);
        return MachineConversion.build(machine, plan, "detector-11-circuito", "Detector 11 · circuito", "Detector 11",
                REGISTRY);
    }

    private static List<Component> flipFlops(ComponentDefinition definition) {
        List<String> types = List.of(FlipFlopKind.D.typeId(), FlipFlopKind.JK.typeId(), FlipFlopKind.T.typeId());
        return definition.body().components().stream().filter(component -> types.contains(component.typeId()))
                .toList();
    }

    private static long gateCount(ComponentDefinition definition) {
        return definition.body().components().stream()
                .filter(component -> GateCost.family(component.typeId(), component.parameters()).isPresent())
                .count();
    }
}
