package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.terminal.TypingEdit;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** {@link SimulationEngine#apply}: the one entry point of every input, and the listener that sees them first. */
class SimulationEngineApplyTest {

    private static final int CAPACITY = 3;

    private final SimulationEngine engine = new SimulationEngine();
    private final List<Byte> received = new ArrayList<>();
    private final List<TypingEdit> edits = new ArrayList<>();

    /** A part that keeps up to {@link #CAPACITY} bytes. */
    private final class Typist implements Behavior {

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
        }

        @Override
        public boolean acceptsTyping() {
            return true;
        }

        @Override
        public int acceptBytes(BehaviorContext context, byte[] bytes) {
            int accepted = Math.min(bytes.length, CAPACITY - received.size());
            for (int index = 0; index < accepted; index++) {
                received.add(bytes[index]);
            }
            return accepted;
        }

        @Override
        public void editTyping(BehaviorContext context, TypingEdit edit) {
            edits.add(edit);
        }
    }

    private void simulate() {
        ComponentType typist = new ComponentType("typist", ComponentCategory.INPUT_OUTPUT, new GridSize(2, 2),
                List.of(PinSpec.output("D", 2, 1, 8)), List.of(), parameters -> new Typist());
        ComponentType switchType = StandardComponentTypes.registry().require(StandardComponentTypes.SWITCH)
                .specializedFor(Map.of("value", "0"));
        engine.update(new FlatCircuit(List.of(new FlatComponent("keys", typist, Map.of()),
                new FlatComponent("s", switchType, Map.of("value", "0"))),
                List.of(new FlatNet("data", List.of(new FlatPinRef("keys", 0)), 8, false),
                        new FlatNet("n", List.of(new FlatPinRef("s", 0)), 1, false))));
    }

    @Test
    void setInputAndInteractReachTheEngine() {
        simulate();

        engine.apply(new SimulationInput.SetInput("s", Value.ONE));
        assertThat(engine.snapshot().netValue("n")).isEqualTo(Value.ONE);

        engine.apply(new SimulationInput.Interact("s"));
        assertThat(engine.snapshot().componentState("s")).isEqualTo(new VisibleState.SwitchState(Value.ZERO));
        assertThatThrownBy(() -> engine.apply(new SimulationInput.SetInput("missing", Value.ONE)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void interactBitAndLiveValuesAreInputs() {
        simulate();

        engine.apply(new SimulationInput.InteractBit("s", 0));
        assertThat(engine.snapshot().netValue("n")).isEqualTo(Value.ONE);
        engine.apply(new SimulationInput.InteractBit("s", 0));

        Map<String, Map<String, Object>> toOne = Map.of("s", Map.of("value", "1"));
        assertThat(engine.apply(new SimulationInput.TakeLiveValues(toOne)).changed()).isTrue();
        assertThat(engine.snapshot().netValue("n")).isEqualTo(Value.ONE);
        assertThat(engine.apply(new SimulationInput.TakeLiveValues(toOne)).changed()).isFalse();
    }

    @Test
    void typingReturnsWhatThePartTookAndAFullQueueTakesLess() {
        simulate();

        assertThat(engine.apply(new SimulationInput.TypeBytes("keys", new byte[]{1, 2})).taken()).isEqualTo(2);
        assertThat(engine.apply(new SimulationInput.TypeBytes("keys", new byte[]{3, 4})).taken()).isEqualTo(1);
        assertThat(engine.apply(new SimulationInput.TypeBytes("keys", new byte[]{5})).taken()).isZero();
        assertThat(received).containsExactly((byte) 1, (byte) 2, (byte) 3);
        assertThat(engine.apply(new SimulationInput.TypeBytes("missing", new byte[]{5})).taken()).isZero();
    }

    @Test
    void typedCharactersStopAtTheFirstOneNotTakenWhole() {
        simulate();

        InputResult result = engine.apply(new SimulationInput.TypeCharacters("keys",
                List.of(new byte[]{1}, new byte[]{2, 3}, new byte[]{4})));

        assertThat(result.taken()).isEqualTo(2);
        assertThat(received).hasSize(CAPACITY);
    }

    @Test
    void editsAndTheRestOfTheInputsOnAnUnknownPartChangeNothing() {
        simulate();

        engine.apply(new SimulationInput.EditTyping("keys", TypingEdit.CURSOR_HOME));
        engine.apply(new SimulationInput.RestoreMemory("missing"));
        engine.apply(new SimulationInput.ClearTerminal("missing"));
        engine.apply(new SimulationInput.RereadGlyphs("missing"));

        assertThat(edits).containsExactly(TypingEdit.CURSOR_HOME);
    }

    @Test
    void theTrackedVariantReportsTheNetsThatChanged() {
        simulate();

        InputResult.Tracked tracked = engine.applyTracked(new SimulationInput.Interact("s"));

        assertThat(tracked.step().changedNets()).contains("n");
        assertThat(tracked.step().time()).isEqualTo(engine.now());
    }

    @Test
    void theListenerSeesEveryInputInOrderWithTheEventsRunBeforeIt() {
        simulate();
        List<String> seen = new ArrayList<>();
        engine.setInputListener((eventsRun, input) -> seen.add(eventsRun + " " + input));
        long beforeFirst = engine.eventsRun();
        SimulationInput first = new SimulationInput.Interact("s");
        SimulationInput second = new SimulationInput.SetInput("s", Value.ZERO);

        engine.apply(first);
        long afterFirst = engine.eventsRun();
        engine.applyTracked(second);

        assertThat(seen).containsExactly(beforeFirst + " " + first, afterFirst + " " + second);
        engine.setInputListener(null);
        engine.apply(first);
        assertThat(seen).hasSize(2);
    }

    @Test
    void thePublicInputMethodsGoThroughTheListenerToo() {
        simulate();
        List<SimulationInput> seen = new ArrayList<>();
        engine.setInputListener((eventsRun, input) -> seen.add(input));

        engine.interact("s");
        engine.interactBit("s", 0);
        engine.setInput("s", Value.ZERO);
        engine.typeBytes("keys", new byte[]{9});
        engine.typeCharacters("keys", List.of(new byte[]{8}));
        engine.editTyping("keys", TypingEdit.CURSOR_END);
        engine.restoreInitialState("s");
        engine.clearTerminal("s");
        engine.rereadTerminalGlyphs("s");
        engine.takeLiveValues(Map.of());

        assertThat(seen).extracting(input -> input.getClass().getSimpleName()).containsExactly("Interact",
                "InteractBit", "SetInput", "TypeBytes", "TypeCharacters", "EditTyping", "RestoreMemory",
                "ClearTerminal", "RereadGlyphs", "TakeLiveValues");
    }
}
