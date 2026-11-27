package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.GateHarness;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The optional asynchronous CLR and PRE of every flip-flop (D, JK, T, SR): active high, CLR wins, edges are ignored
 * while one is held, unconnected reads 0, and a flip-flop without the option has the pins it always had.
 */
class FlipFlopClearPresetTest {

    private static final String OPTION = StandardComponentTypes.CLEAR_AND_PRESET;
    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    /** One flip-flop kind: pin indices with the option on, and the inputs that make a falling edge set or reset Q. */
    private record Kind(String typeId, int clock, int output, int notOutput, int clear, int preset,
                        Map<Integer, Value> setting, Map<Integer, Value> resetting) {

        @Override
        public String toString() {
            return typeId;
        }

        GateHarness harness() {
            return new GateHarness(typeId, Map.of(OPTION, true)).advance(2);
        }
    }

    static Stream<Kind> kinds() {
        return Stream.of(
                new Kind(StandardComponentTypes.FLIP_FLOP_DATA, 2, 1, 3, 4, 5, Map.of(0, Value.ONE),
                        Map.of(0, Value.ZERO)),
                new Kind(SequentialTypes.FLIP_FLOP_JK, 2, 3, 4, 5, 6, Map.of(0, Value.ONE, 1, Value.ZERO),
                        Map.of(0, Value.ZERO, 1, Value.ONE)),
                new Kind(SequentialTypes.FLIP_FLOP_T, 1, 2, 3, 4, 5, Map.of(0, Value.ONE), Map.of(0, Value.ONE)),
                new Kind(SequentialTypes.FLIP_FLOP_SR, 2, 3, 4, 5, 6, Map.of(0, Value.ONE, 1, Value.ZERO),
                        Map.of(0, Value.ZERO, 1, Value.ONE)));
    }

    private static GateHarness inputs(GateHarness harness, Map<Integer, Value> values) {
        values.forEach(harness::set);
        return harness.advance(2);
    }

    private static GateHarness fallingEdge(GateHarness harness, Kind kind) {
        return harness.set(kind.clock(), Value.ONE).advance(2).set(kind.clock(), Value.ZERO).advance(2);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void clearForcesQToZeroAtOnceWhateverTheClockIs(Kind kind) {
        GateHarness harness = inputs(kind.harness(), kind.setting());
        fallingEdge(harness, kind);
        assertThat(harness.output(kind.output())).isEqualTo(Value.ONE);

        harness.set(kind.clock(), Value.ONE).advance(2);
        harness.set(kind.clear(), Value.ONE).advance(2);

        assertThat(harness.output(kind.output())).as("clock high").isEqualTo(Value.ZERO);
        assertThat(harness.output(kind.notOutput())).isEqualTo(Value.ONE);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void presetForcesQToOneAtOnceWithTheClockLow(Kind kind) {
        GateHarness harness = kind.harness();
        harness.set(kind.clock(), Value.ZERO).advance(2);

        harness.set(kind.preset(), Value.ONE).advance(2);

        assertThat(harness.output(kind.output())).isEqualTo(Value.ONE);
        assertThat(harness.output(kind.notOutput())).isEqualTo(Value.ZERO);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void clearWinsWhenBothAreHeld(Kind kind) {
        GateHarness harness = kind.harness();

        harness.set(kind.preset(), Value.ONE).set(kind.clear(), Value.ONE).advance(2);

        assertThat(harness.output(kind.output())).isEqualTo(Value.ZERO);
        assertThat(harness.output(kind.notOutput())).isEqualTo(Value.ONE);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void clearBeatsAPresetThatIsAlreadyHeldAndPresetTakesOverWhenClearGoes(Kind kind) {
        GateHarness harness = kind.harness();
        harness.set(kind.preset(), Value.ONE).advance(2);
        assertThat(harness.output(kind.output())).isEqualTo(Value.ONE);

        harness.set(kind.clear(), Value.ONE).advance(2);
        assertThat(harness.output(kind.output())).isEqualTo(Value.ZERO);

        harness.set(kind.clear(), Value.ZERO).advance(2);
        assertThat(harness.output(kind.output())).as("PRE is still held").isEqualTo(Value.ONE);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void edgesAreIgnoredWhileClearIsHeldAndQStaysAfterItIsReleased(Kind kind) {
        GateHarness harness = kind.harness();
        harness.set(kind.clear(), Value.ONE).advance(2);
        inputs(harness, kind.setting());

        fallingEdge(harness, kind);
        assertThat(harness.output(kind.output())).as("edge ignored").isEqualTo(Value.ZERO);

        harness.set(kind.clear(), Value.ZERO).advance(2);
        assertThat(harness.output(kind.output())).as("released, Q holds").isEqualTo(Value.ZERO);
        fallingEdge(harness, kind);
        assertThat(harness.output(kind.output())).as("a later edge counts").isEqualTo(Value.ONE);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void edgesAreIgnoredWhilePresetIsHeld(Kind kind) {
        GateHarness harness = kind.harness();
        harness.set(kind.preset(), Value.ONE).advance(2);
        inputs(harness, kind.resetting());

        fallingEdge(harness, kind);

        assertThat(harness.output(kind.output())).isEqualTo(Value.ONE);
        harness.set(kind.preset(), Value.ZERO).advance(2);
        assertThat(harness.output(kind.output())).as("released, Q holds").isEqualTo(Value.ONE);
        fallingEdge(harness, kind);
        assertThat(harness.output(kind.output())).as("a later edge counts").isEqualTo(Value.ZERO);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void unconnectedClearAndPresetReadZeroSoTheFlipFlopClocksAsUsual(Kind kind) {
        GateHarness harness = inputs(kind.harness(), kind.setting());

        fallingEdge(harness, kind);

        assertThat(harness.output(kind.output())).isEqualTo(Value.ONE);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void withTheOptionOffTheExtraPinsDoNotExist(Kind kind) {
        ComponentType type = registry.require(kind.typeId());

        assertThat(type.pins()).extracting(PinSpec::name).doesNotContain("clr", "pre");
        assertThat(type.pins()).hasSize(kind.clear());
        assertThat(type.parameterNamed(OPTION)).isPresent();
        assertThat(type.parameterNamed(OPTION).orElseThrow().defaultValue()).isEqualTo(false);
    }

    @ParameterizedTest
    @MethodSource("kinds")
    void withTheOptionOnClearIsOnTheBottomEdgeAndPresetOnTheTopOneAfterEveryOldPin(Kind kind) {
        ComponentType base = registry.require(kind.typeId());
        ComponentType shown = base.specializedFor(Map.of(OPTION, true));

        assertThat(shown.pins()).extracting(PinSpec::name).startsWith(
                base.pins().stream().map(PinSpec::name).toArray(String[]::new)).endsWith("clr", "pre");
        assertThat(shown.pin(kind.clear()).position()).isEqualTo(new GridPoint(1, 4));
        assertThat(shown.pin(kind.preset()).position()).isEqualTo(new GridPoint(2, 0));
        assertThat(shown.size()).isEqualTo(base.size());
    }

    @Test
    void aDFlipFlopWithoutQNotHasClearAndPresetRightAfterItsClock() {
        Map<String, Object> parameters = Map.of(OPTION, true, StandardComponentTypes.SHOW_INVERTED, false);
        ComponentType type = registry.require(StandardComponentTypes.FLIP_FLOP_DATA).specializedFor(parameters);

        assertThat(type.pins()).extracting(PinSpec::name).containsExactly("d", "q", "clock", "clr", "pre");
        GateHarness harness = new GateHarness(StandardComponentTypes.FLIP_FLOP_DATA, parameters).advance(2);
        harness.set(3, Value.ONE).advance(2);
        harness.set(3, Value.ZERO).advance(2);
        harness.set(4, Value.ONE).advance(2);
        assertThat(harness.output(1)).isEqualTo(Value.ONE);
    }

    @Test
    void aFileWithoutTheParameterOpensWithTheOldPinsAndTheOptionOff() throws Exception {
        String file = """
                {"format": "vsim2", "formatVersion": 7, "kind": "circuit", "name": "old",
                 "components": [{"id": "c1", "type": "flip-flop-jk", "x": 10, "y": 10, "rotation": 0, "label": "",
                                 "parameters": {"delay": 1}}],
                 "wires": [], "labels": [], "probes": []}
                """;

        CircuitDocument document = new CircuitFormat(registry).read(file);

        Component flipFlop = document.components().getFirst();
        assertThat(registry.typeOf(flipFlop).pins()).hasSize(5);
        assertThat(registry.typeOf(flipFlop).resolveParameters(flipFlop.parameters())).containsEntry(OPTION, false);
    }

    @Test
    void theOptionSurvivesSavingAndReading() throws Exception {
        CircuitDocument document = new CircuitDocument();
        ComponentType type = registry.require(SequentialTypes.FLIP_FLOP_T);
        document.add(type.newComponent(document.newComponentId(), new GridPoint(10, 10), Rotation.R0,
                Map.of(OPTION, true), ""));
        CircuitFormat format = new CircuitFormat(registry);

        CircuitDocument again = format.read(format.write(document));

        assertThat(registry.typeOf(again.components().getFirst()).pins()).extracting(PinSpec::name)
                .containsExactly("t", "clock", "q", "nQ", "clr", "pre");
    }
}
