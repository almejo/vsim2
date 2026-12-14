package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

/** «Volver atrás»: a machine's behaviour saves its state and, restored, runs on exactly as the original did. */
class StateMachineBehaviorStateTest {

    private static final int X = 0;
    private static final int RST = 1;
    private static final int CLK = 2;
    private static final int Z = 3;
    private static final int STATE = 4;
    private static final MachinePinLayout LAYOUT = new MachinePinLayout(OptionalInt.empty(), Map.of("x", X), RST, CLK,
            OptionalInt.empty(), Map.of("Z", Z), STATE);

    /** The detector of two 1s: the outputs belong to the states. */
    @Test
    void aMooreMachineRewoundRunsOnAsTheOriginalDid() {
        assertRewindIsExact(MachineExamples.twoOnesDetector());
    }

    /** The same detector with its output on the arrows (Mealy): it depends on the inputs of the moment. */
    @Test
    void aMealyMachineRewoundRunsOnAsTheOriginalDid() {
        assertRewindIsExact(mealyDetector());
    }

    @Test
    void theUndefinedInputFlagsAreRestored() {
        StateMachine machine = MachineExamples.twoOnesDetector();
        Rig rig = new Rig(machine);
        rig.set(X, Value.HIGH_IMPEDANCE);
        rig.fallingEdge();
        VisibleState before = rig.behavior.visibleState();
        BehaviorState saved = rig.behavior.saveState();
        assertThat(before).isInstanceOfSatisfying(VisibleState.MachineVisibleState.class,
                visible -> assertThat(visible.undefinedInputsAtLastEdge()).containsExactly("x"));

        rig.set(X, Value.ONE);
        rig.fallingEdge();
        rig.fallingEdge();
        assertThat(rig.behavior.visibleState()).isNotEqualTo(before);
        rig.behavior.restoreState(saved);

        assertThat(rig.behavior.visibleState()).isEqualTo(before);
        assertThat(rig.behavior.saveState()).isEqualTo(saved);
    }

    @Test
    void theSavedStateKeepsItsOwnCopiesOfTheMaps() {
        Rig rig = new Rig(MachineExamples.twoOnesDetector());
        BehaviorState saved = rig.behavior.saveState();
        rig.set(X, Value.ONE);
        rig.fallingEdge();
        assertThat(rig.behavior.saveState()).isNotEqualTo(saved);
        assertThat(saved.estimatedBytes()).isGreaterThanOrEqualTo(0);
    }

    private static void assertRewindIsExact(StateMachine machine) {
        Rig rig = new Rig(machine);
        rig.set(X, Value.ONE);
        rig.fallingEdge();
        BehaviorState saved = rig.behavior.saveState();
        VisibleState visibleBefore = rig.behavior.visibleState();

        List<Value> firstRun = rig.script();
        assertThat(rig.behavior.saveState()).isNotEqualTo(saved);
        rig.behavior.restoreState(saved);

        assertThat(rig.behavior.saveState()).isEqualTo(saved);
        assertThat(rig.behavior.visibleState()).isEqualTo(visibleBefore);
        assertThat(rig.script()).isEqualTo(firstRun);
    }

    private static StateMachine mealyDetector() {
        List<MachineState> states = List.of(
                MachineExamples.state("s0", "S0", 0, List.of()),
                MachineExamples.state("s1", "S1", 100, List.of()));
        List<MachineTransition> transitions = List.of(
                new MachineTransition("t0", "s0", "s1", "x", List.of(new OutputAssignment("Z", false))),
                new MachineTransition("t1", "s0", "s0", "x'", List.of(new OutputAssignment("Z", false))),
                new MachineTransition("t2", "s1", "s1", "x", List.of(new OutputAssignment("Z", true))),
                new MachineTransition("t3", "s1", "s0", "x'", List.of(new OutputAssignment("Z", false))));
        return new StateMachine(states, transitions, Optional.of("s0"), List.of("x"), List.of("Z"), false, false,
                StateMachine.EDGE_FALLING, List.of());
    }

    /** A behaviour with its pins as plain values, recording what it drives. */
    private static final class Rig implements BehaviorContext {
        final StateMachineBehavior behavior;
        final Map<Integer, Value> pins = new HashMap<>();
        final List<Value> driven = new ArrayList<>();

        Rig(StateMachine machine) {
            behavior = new StateMachineBehavior(machine, LAYOUT);
            pins.put(X, Value.ZERO);
            pins.put(RST, Value.ZERO);
            pins.put(CLK, Value.ONE);
            behavior.initialize(this);
        }

        void set(int pin, Value value) {
            pins.put(pin, value);
            behavior.inputChanged(this, pin);
        }

        void fallingEdge() {
            set(CLK, Value.ONE);
            set(CLK, Value.ZERO);
        }

        /** Runs across state changes and a reset; returns what the output and state pins were driven with. */
        List<Value> script() {
            driven.clear();
            set(X, Value.ONE);
            fallingEdge();
            fallingEdge();
            set(RST, Value.ONE);
            set(RST, Value.ZERO);
            set(X, Value.ZERO);
            fallingEdge();
            set(X, Value.ONE);
            fallingEdge();
            set(X, Value.ZERO);
            fallingEdge();
            return List.copyOf(driven);
        }

        @Override
        public Value input(int pinIndex) {
            return pins.getOrDefault(pinIndex, Value.HIGH_IMPEDANCE);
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
}
