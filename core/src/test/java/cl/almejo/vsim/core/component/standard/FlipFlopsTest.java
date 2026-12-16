package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.GateHarness;
import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinDirection;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ProbeTarget;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The «Secuenciales» flip-flops: D (with Q̅ appended as its last pin), JK, T and SR. All of them act on the clock's
 * falling edge (1 to 0), start at Q = 0 and Q̅ = 1, and have Q̅ under Q on the right edge.
 */
class FlipFlopsTest {

    private static final int DATA_CLOCK = 2;
    private static final int DATA_OUTPUT = 1;
    private static final int DATA_NOT_OUTPUT = 3;
    /** JK and SR: the two inputs, the clock, Q and Q̅. */
    private static final int FIRST_INPUT = 0;
    private static final int SECOND_INPUT = 1;
    private static final int TWO_INPUT_CLOCK = 2;
    private static final int TWO_INPUT_OUTPUT = 3;
    private static final int TWO_INPUT_NOT_OUTPUT = 4;
    /** T: T, the clock, Q and Q̅. */
    private static final int TOGGLE = 0;
    private static final int TOGGLE_CLOCK = 1;
    private static final int TOGGLE_OUTPUT = 2;
    private static final int TOGGLE_NOT_OUTPUT = 3;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();

    private static GateHarness fallingEdge(GateHarness harness, int clockPin) {
        return harness.set(clockPin, Value.ONE).advance(2).set(clockPin, Value.ZERO).advance(2);
    }

    private static int pinNamed(ComponentType type, String name) {
        return type.pins().stream().map(PinSpec::name).toList().indexOf(name);
    }

    private static Value bit(int value) {
        return value == 1 ? Value.ONE : Value.ZERO;
    }

    @Test
    void theDFlipFlopKeepsItsPinsAndAppendsNotQUnderQ() {
        ComponentType flipFlop = registry.require(StandardComponentTypes.FLIP_FLOP_DATA);
        assertThat(flipFlop.pins()).extracting(PinSpec::name).containsExactly("d", "q", "clock", "nQ");
        assertThat(flipFlop.pins()).extracting(PinSpec::position).containsExactly(new GridPoint(0, 2),
                new GridPoint(4, 2), new GridPoint(2, 4), new GridPoint(4, 3));
        assertThat(flipFlop.pin(DATA_NOT_OUTPUT).direction()).isEqualTo(PinDirection.OUTPUT);
    }

    @Test
    void aDFlipFlopWhoseDIsInConflictOrZStoresUndefinedOnBothOutputs() {
        for (Value undefinedData : List.of(Value.ONE.withConflict(), Value.HIGH_IMPEDANCE)) {
            Value[] inputs = {undefinedData, Value.HIGH_IMPEDANCE, Value.ONE, Value.HIGH_IMPEDANCE};
            Map<Integer, Value> driven = new TreeMap<>();
            BehaviorContext context = new BehaviorContext() {
                @Override
                public Value input(int pinIndex) {
                    return inputs[pinIndex];
                }

                @Override
                public void drive(int pinIndex, Value value, long delay) {
                    driven.put(pinIndex, value);
                }

                @Override
                public void schedule(long delay, Runnable action) {
                }

                @Override
                public long now() {
                    return 0;
                }
            };
            Behavior behavior = registry.require(StandardComponentTypes.FLIP_FLOP_DATA)
                    .createBehavior(Map.of("showInverted", true));
            behavior.initialize(context);
            inputs[DATA_CLOCK] = Value.ZERO;
            behavior.inputChanged(context, DATA_CLOCK);
            assertThat(driven.get(DATA_OUTPUT)).as("Q for %s", undefinedData).isEqualTo(Value.HIGH_IMPEDANCE);
            assertThat(driven.get(DATA_NOT_OUTPUT)).as("QN for %s", undefinedData).isEqualTo(Value.HIGH_IMPEDANCE);
        }
    }

    @Test
    void anOldDFlipFlopFileOpensWithItsPinsAndProbesWhereTheyWere() throws Exception {
        String formatFour = """
                {"format": "vsim2", "formatVersion": 4, "kind": "circuit", "name": "old",
                 "components": [{"id": "c1", "type": "flip-flop-data", "x": 10, "y": 10, "rotation": 0, "label": "",
                                 "parameters": {"delay": 1}}],
                 "wires": [{"id": "w2", "x1": 14, "y1": 12, "x2": 18, "y2": 12}], "labels": [],
                 "probes": [{"id": "p1", "component": "c1", "pin": 2}]}
                """;

        CircuitDocument document = new CircuitFormat(registry).read(formatFour);

        Component flipFlop = document.components().getFirst();
        ComponentType type = registry.typeOf(flipFlop);
        assertThat(type.pinLocation(flipFlop, DATA_OUTPUT)).isEqualTo(new GridPoint(14, 12));
        assertThat(type.pinLocation(flipFlop, DATA_CLOCK)).isEqualTo(new GridPoint(12, 14));
        assertThat(document.probes().getFirst().target())
                .isEqualTo(new ProbeTarget.PinTarget(flipFlop.id(), DATA_CLOCK));
        assertThat(document.wires()).as("no wire added").hasSize(1);
        assertThat(type.pins()).as("an old D flip-flop opens without Q̅").hasSize(3);
    }

    @Test
    void theDFlipFlopDrivesNotQAsTheComplementOfQ() {
        GateHarness harness = new GateHarness(StandardComponentTypes.FLIP_FLOP_DATA).set(0, Value.ONE)
                .set(DATA_CLOCK, Value.ZERO).advance(2);
        assertThat(harness.output(DATA_OUTPUT)).isEqualTo(Value.ZERO);
        assertThat(harness.output(DATA_NOT_OUTPUT)).isEqualTo(Value.ONE);

        fallingEdge(harness, DATA_CLOCK);

        assertThat(harness.output(DATA_OUTPUT)).isEqualTo(Value.ONE);
        assertThat(harness.output(DATA_NOT_OUTPUT)).isEqualTo(Value.ZERO);
    }

    @Test
    void aDFlipFlopWithoutNotQLatchesDOnQAsBefore() {
        GateHarness harness = new GateHarness(StandardComponentTypes.FLIP_FLOP_DATA,
                Map.of(StandardComponentTypes.SHOW_INVERTED, false)).set(0, Value.ONE).set(DATA_CLOCK, Value.ZERO)
                .advance(2);
        assertThat(harness.output(DATA_OUTPUT)).isEqualTo(Value.ZERO);

        fallingEdge(harness, DATA_CLOCK);

        assertThat(harness.output(DATA_OUTPUT)).isEqualTo(Value.ONE);
    }

    @Test
    void theNewFlipFlopsAreSequentialPartsWithTheShapeOfTheDFlipFlop() {
        assertThat(registry.require(SequentialTypes.FLIP_FLOP_JK).pins()).extracting(PinSpec::name)
                .containsExactly("j", "k", "clock", "q", "nQ");
        assertThat(registry.require(SequentialTypes.FLIP_FLOP_SR).pins()).extracting(PinSpec::name)
                .containsExactly("s", "r", "clock", "q", "nQ");
        assertThat(registry.require(SequentialTypes.FLIP_FLOP_T).pins()).extracting(PinSpec::name)
                .containsExactly("t", "clock", "q", "nQ");
        assertThat(registry.require(SequentialTypes.FLIP_FLOP_JK).pins()).extracting(PinSpec::position)
                .containsExactly(new GridPoint(0, 1), new GridPoint(0, 3), new GridPoint(2, 4),
                        new GridPoint(4, 1), new GridPoint(4, 3));
        assertThat(registry.require(SequentialTypes.FLIP_FLOP_T).pins()).extracting(PinSpec::position)
                .containsExactly(new GridPoint(0, 2), new GridPoint(2, 4), new GridPoint(4, 2), new GridPoint(4, 3));
        for (String typeId : SequentialTypes.FLIP_FLOPS) {
            ComponentType type = registry.require(typeId);
            assertThat(type.category()).as(typeId).isEqualTo(ComponentCategory.SEQUENTIAL);
            assertThat(type.size()).as(typeId)
                    .isEqualTo(registry.require(StandardComponentTypes.FLIP_FLOP_DATA).size());
        }
        for (String typeId : List.of(SequentialTypes.FLIP_FLOP_JK, SequentialTypes.FLIP_FLOP_T,
                SequentialTypes.FLIP_FLOP_SR)) {
            assertThat(registry.require(typeId).parameters()).extracting(parameter -> parameter.name())
                    .as(typeId).containsExactly(StandardComponentTypes.CLEAR_AND_PRESET, "delay");
        }
        assertThat(registry.require(StandardComponentTypes.FLIP_FLOP_DATA).parameters())
                .extracting(parameter -> parameter.name())
                .containsExactly(StandardComponentTypes.SHOW_INVERTED, StandardComponentTypes.CLEAR_AND_PRESET,
                        "delay");
    }

    @Test
    void everyFlipFlopStartsAtQZeroAndNotQOne() {
        for (String typeId : SequentialTypes.FLIP_FLOPS) {
            ComponentType type = registry.require(typeId);
            GateHarness harness = new GateHarness(typeId).advance(2);
            assertThat(harness.output(pinNamed(type, "q"))).as(typeId + " Q").isEqualTo(Value.ZERO);
            assertThat(harness.output(pinNamed(type, "nQ"))).as(typeId + " Q̅").isEqualTo(Value.ONE);
        }
    }

    @ParameterizedTest(name = "Q = {0}, J = {1}, K = {2} → Q = {3}")
    @CsvSource({
            "0,0,0,0", "1,0,0,1",
            "0,0,1,0", "1,0,1,0",
            "0,1,0,1", "1,1,0,1",
            "0,1,1,1", "1,1,1,0"})
    void theJkFlipFlopHoldsResetsSetsAndToggles(int before, int jay, int kay, int after) {
        GateHarness harness = jkAt(before);

        harness.set(FIRST_INPUT, bit(jay)).set(SECOND_INPUT, bit(kay)).advance(2);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).as("nothing changes before the edge").isEqualTo(bit(before));
        fallingEdge(harness, TWO_INPUT_CLOCK);

        assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(bit(after));
        assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).isEqualTo(bit(1 - after));
    }

    private static GateHarness jkAt(int value) {
        GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_JK).set(TWO_INPUT_CLOCK, Value.ZERO)
                .set(FIRST_INPUT, bit(value)).set(SECOND_INPUT, bit(1 - value)).advance(2);
        return fallingEdge(harness, TWO_INPUT_CLOCK);
    }

    @Test
    void theJkFlipFlopActsOnlyOnTheFallingEdge() {
        GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_JK).set(FIRST_INPUT, Value.ONE)
                .set(SECOND_INPUT, Value.ZERO).set(TWO_INPUT_CLOCK, Value.ZERO).advance(2);

        harness.set(TWO_INPUT_CLOCK, Value.ONE).advance(2);

        assertThat(harness.output(TWO_INPUT_OUTPUT)).as("a rising edge does nothing").isEqualTo(Value.ZERO);
        harness.set(TWO_INPUT_CLOCK, Value.ZERO).advance(2);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(Value.ONE);
    }

    @Test
    void theTFlipFlopTogglesWithTOneAndHoldsWithTZero() {
        GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_T).set(TOGGLE, Value.ONE)
                .set(TOGGLE_CLOCK, Value.ZERO).advance(2);

        fallingEdge(harness, TOGGLE_CLOCK);
        assertThat(harness.output(TOGGLE_OUTPUT)).isEqualTo(Value.ONE);
        assertThat(harness.output(TOGGLE_NOT_OUTPUT)).isEqualTo(Value.ZERO);
        fallingEdge(harness, TOGGLE_CLOCK);
        assertThat(harness.output(TOGGLE_OUTPUT)).isEqualTo(Value.ZERO);

        harness.set(TOGGLE, Value.ZERO);
        fallingEdge(harness, TOGGLE_CLOCK);
        assertThat(harness.output(TOGGLE_OUTPUT)).isEqualTo(Value.ZERO);
        assertThat(harness.output(TOGGLE_NOT_OUTPUT)).isEqualTo(Value.ONE);
    }

    @Test
    void theSrFlipFlopSetsResetsAndHolds() {
        GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_SR).set(TWO_INPUT_CLOCK, Value.ZERO)
                .set(FIRST_INPUT, Value.ONE).set(SECOND_INPUT, Value.ZERO).advance(2);

        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(Value.ONE);
        harness.set(FIRST_INPUT, Value.ZERO);
        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).as("00 holds").isEqualTo(Value.ONE);
        harness.set(SECOND_INPUT, Value.ONE);
        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(Value.ZERO);
        assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).isEqualTo(Value.ONE);
    }

    @Test
    void theSrForbiddenStateShowsBothOutputsAtZeroUntilAValidCombination() {
        GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_SR).set(TWO_INPUT_CLOCK, Value.ZERO)
                .set(FIRST_INPUT, Value.ONE).set(SECOND_INPUT, Value.ONE).advance(2);

        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(Value.ZERO);
        assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).isEqualTo(Value.ZERO);

        harness.set(FIRST_INPUT, Value.ZERO).set(SECOND_INPUT, Value.ZERO);
        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).as("00 holds the forbidden state").isEqualTo(Value.ZERO);

        harness.set(FIRST_INPUT, Value.ONE);
        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(Value.ONE);
        assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).isEqualTo(Value.ZERO);
    }

    @Test
    void anUndefinedInputAtTheEdgeLeavesBothOutputsInZ() {
        GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_JK).set(TWO_INPUT_CLOCK, Value.ZERO)
                .set(FIRST_INPUT, Value.ONE).advance(2);

        fallingEdge(harness, TWO_INPUT_CLOCK);

        assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(Value.HIGH_IMPEDANCE);
        assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).isEqualTo(Value.HIGH_IMPEDANCE);
    }

    @Test
    void anSrFlipFlopWithEitherInputUndefinedAtTheEdgeLeavesBothOutputsInZ() {
        for (int definedInput : new int[]{FIRST_INPUT, SECOND_INPUT}) {
            GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_SR).set(TWO_INPUT_CLOCK, Value.ZERO)
                    .set(definedInput, Value.ONE).advance(2);

            fallingEdge(harness, TWO_INPUT_CLOCK);

            assertThat(harness.output(TWO_INPUT_OUTPUT)).isEqualTo(Value.HIGH_IMPEDANCE);
            assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).isEqualTo(Value.HIGH_IMPEDANCE);
        }
    }

    @Test
    void togglingAnUndefinedQLeavesItInZAndASetDefinesItAgain() {
        GateHarness harness = new GateHarness(SequentialTypes.FLIP_FLOP_JK).set(TWO_INPUT_CLOCK, Value.ZERO)
                .set(FIRST_INPUT, Value.ONE).advance(2);
        fallingEdge(harness, TWO_INPUT_CLOCK);

        harness.set(SECOND_INPUT, Value.ONE);
        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).as("J K = 11 over Z").isEqualTo(Value.HIGH_IMPEDANCE);
        assertThat(harness.output(TWO_INPUT_NOT_OUTPUT)).isEqualTo(Value.HIGH_IMPEDANCE);

        harness.set(SECOND_INPUT, Value.ZERO);
        fallingEdge(harness, TWO_INPUT_CLOCK);
        assertThat(harness.output(TWO_INPUT_OUTPUT)).as("J K = 10").isEqualTo(Value.ONE);
    }

    @Test
    void theOutputsOfADefinedBitAreShared() {
        assertThat(ClockedFlipFlopBehavior.Outputs.of(Value.ZERO)).isSameAs(ClockedFlipFlopBehavior.Outputs.POWER_ON);
        assertThat(ClockedFlipFlopBehavior.Outputs.of(Value.ONE)).isSameAs(ClockedFlipFlopBehavior.Outputs.SET);
        assertThat(ClockedFlipFlopBehavior.toggled(ClockedFlipFlopBehavior.Outputs.SET))
                .isSameAs(ClockedFlipFlopBehavior.Outputs.POWER_ON);
        assertThat(ClockedFlipFlopBehavior.Outputs.of(Value.HIGH_IMPEDANCE))
                .isEqualTo(new ClockedFlipFlopBehavior.Outputs(Value.HIGH_IMPEDANCE, Value.HIGH_IMPEDANCE));
        assertThat(ClockedFlipFlopBehavior.Outputs.of(Value.ONE.withConflict()))
                .isEqualTo(new ClockedFlipFlopBehavior.Outputs(Value.ONE.withConflict(), Value.HIGH_IMPEDANCE));
    }

    /** A context that remembers what the behavior drives, with inputs the test sets. */
    private static final class RecordingContext implements BehaviorContext {
        private final Value[] inputs;
        private final List<Value> driven = new ArrayList<>();

        RecordingContext(int pinCount) {
            inputs = new Value[pinCount];
            Arrays.fill(inputs, Value.HIGH_IMPEDANCE);
        }

        @Override
        public Value input(int pinIndex) {
            return inputs[pinIndex];
        }

        @Override
        public void drive(int pinIndex, Value value, long delay) {
            driven.add(value);
        }

        @Override
        public void schedule(long delay, Runnable action) {
        }

        @Override
        public long now() {
            return 0;
        }
    }

    /** One falling edge of {@code clockPin} with {@code data} on the pins from 0; what it drove, in order. */
    private static List<Value> driveAtEdge(Behavior behavior, RecordingContext context, int clockPin, int... data) {
        for (int index = 0; index < data.length; index++) {
            context.inputs[index] = bit(data[index]);
        }
        context.inputs[clockPin] = Value.ONE;
        behavior.inputChanged(context, clockPin);
        context.driven.clear();
        context.inputs[clockPin] = Value.ZERO;
        behavior.inputChanged(context, clockPin);
        return List.copyOf(context.driven);
    }

    private static Behavior startedBehavior(String typeId, RecordingContext context) {
        Behavior behavior = StandardComponentTypes.registry().require(typeId).createBehavior(Map.of());
        behavior.initialize(context);
        return behavior;
    }

    @Test
    void aHoldDrivesNothingAndASetOverAnAlreadySetQDrives() {
        RecordingContext jk = new RecordingContext(5);
        Behavior jkBehavior = startedBehavior(SequentialTypes.FLIP_FLOP_JK, jk);
        assertThat(driveAtEdge(jkBehavior, jk, TWO_INPUT_CLOCK, 0, 0)).as("JK 00 holds").isEmpty();
        assertThat(driveAtEdge(jkBehavior, jk, TWO_INPUT_CLOCK, 1, 0)).as("JK 10 sets").containsExactly(Value.ONE,
                Value.ZERO);
        assertThat(driveAtEdge(jkBehavior, jk, TWO_INPUT_CLOCK, 1, 0)).as("JK 10 over Q = 1").containsExactly(
                Value.ONE, Value.ZERO);
        assertThat(driveAtEdge(jkBehavior, jk, TWO_INPUT_CLOCK, 0, 0)).as("JK 00 holds Q = 1").isEmpty();

        RecordingContext setReset = new RecordingContext(5);
        Behavior setResetBehavior = startedBehavior(SequentialTypes.FLIP_FLOP_SR, setReset);
        assertThat(driveAtEdge(setResetBehavior, setReset, TWO_INPUT_CLOCK, 0, 0)).as("SR 00 holds").isEmpty();
        assertThat(driveAtEdge(setResetBehavior, setReset, TWO_INPUT_CLOCK, 1, 0)).as("SR 10 sets").containsExactly(
                Value.ONE, Value.ZERO);
        assertThat(driveAtEdge(setResetBehavior, setReset, TWO_INPUT_CLOCK, 1, 0)).as("SR 10 over Q = 1")
                .containsExactly(Value.ONE, Value.ZERO);
        assertThat(driveAtEdge(setResetBehavior, setReset, TWO_INPUT_CLOCK, 0, 0)).as("SR 00 holds Q = 1").isEmpty();

        RecordingContext toggle = new RecordingContext(4);
        Behavior toggleBehavior = startedBehavior(SequentialTypes.FLIP_FLOP_T, toggle);
        assertThat(driveAtEdge(toggleBehavior, toggle, TOGGLE_CLOCK, 0)).as("T 0 holds").isEmpty();
        assertThat(driveAtEdge(toggleBehavior, toggle, TOGGLE_CLOCK, 1)).as("T 1 toggles").containsExactly(Value.ONE,
                Value.ZERO);
    }
}
