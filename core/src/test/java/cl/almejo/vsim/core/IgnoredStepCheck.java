package cl.almejo.vsim.core;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks what a part promises with {@link Behavior#ignoredStep}: two copies of it get the same random inputs (Z and
 * conflicts too), one told about every change and the other without the ignored steps, and both must drive the same at
 * the same times and show the same, also after going back to a saved state.
 */
public final class IgnoredStepCheck {

    private static final int STEPS = 3_000;

    private IgnoredStepCheck() {
    }

    /** Whether a part of {@code type} with {@code parameters} ignores a step on some pin. */
    public static boolean ignoresSomething(ComponentType type, Map<String, Object> parameters) {
        ComponentType specialized = type.specializedFor(parameters);
        Behavior behavior = specialized.createBehavior(parameters);
        return IntStream.range(0, specialized.pinCount()).anyMatch(pin -> behavior.ignoredStep(pin).isPresent());
    }

    /** Fails when the part behaves differently without its ignored steps, or when no step was ever left out. */
    public static void assertIgnoredStepsChangeNothing(ComponentType type, Map<String, Object> parameters, long seed) {
        Copy everything = new Copy(type.specializedFor(parameters), parameters, false);
        Copy ignoring = new Copy(type.specializedFor(parameters), parameters, true);
        List<Copy> copies = List.of(everything, ignoring);
        Random random = new Random(seed);
        String name = type.id() + " " + parameters + ", seed " + seed + ", step ";
        for (int step = 0; step < STEPS; step++) {
            int pinIndex = everything.inputPins.get(random.nextInt(everything.inputPins.size()));
            Value value = randomValue(random, everything.inputs[pinIndex].width());
            boolean saves = random.nextInt(40) == 0;
            boolean goesBack = random.nextInt(60) == 0;
            for (Copy copy : copies) {
                copy.now++;
                copy.set(pinIndex, value);
                if (saves) {
                    copy.save();
                } else if (goesBack) {
                    copy.goBack();
                }
            }
            assertThat(ignoring.driven).as(name + step).isEqualTo(everything.driven);
            assertThat(ignoring.shown()).as(name + step).isEqualTo(everything.shown());
            copies.forEach(copy -> copy.driven.clear());
        }
        assertThat(ignoring.leftOut).as(name + "steps left out").isPositive();
    }

    /** Mostly 0 and 1 on one bit, so there are many edges; sometimes Z or a conflict. */
    private static Value randomValue(Random random, int width) {
        return switch (random.nextInt(12)) {
            case 0 -> Value.highImpedance(width);
            case 1 -> new Value(width, random.nextLong(), 0L, true);
            default -> Value.of(width, random.nextLong() & Value.maskFor(width));
        };
    }

    /** One copy of the part, told about its changes as the engine does. */
    private static final class Copy implements BehaviorContext {

        private final Behavior behavior;
        private final boolean ignores;
        private final Value[] inputs;
        private final List<Integer> inputPins = new ArrayList<>();
        private final List<String> driven = new ArrayList<>();
        private long now;
        private int leftOut;
        private BehaviorState savedState;
        private Value[] savedInputs;

        Copy(ComponentType type, Map<String, Object> parameters, boolean ignores) {
            this.behavior = type.createBehavior(parameters);
            this.ignores = ignores;
            this.inputs = new Value[type.pinCount()];
            for (int pinIndex = 0; pinIndex < inputs.length; pinIndex++) {
                int width = type.pin(pinIndex).width();
                inputs[pinIndex] = Value.highImpedance(width == PinSpec.ADAPTIVE_WIDTH ? 1 : width);
                if (type.pin(pinIndex).isInput()) {
                    inputPins.add(pinIndex);
                }
            }
            behavior.initialize(this);
            save();
        }

        void set(int pinIndex, Value value) {
            Value before = inputs[pinIndex];
            if (value.equals(before)) {
                return;
            }
            inputs[pinIndex] = value;
            Optional<ClockStep> ignored = behavior.ignoredStep(pinIndex);
            if (ignores && ignored.isPresent() && ignored.get().isFrom(before, value)) {
                leftOut++;
                return;
            }
            behavior.inputChanged(this, pinIndex);
        }

        /** What it shows, without the number that tells one pixel screen from another. */
        String shown() {
            return behavior.visibleState().toString().replaceFirst("owner=\\d+", "owner");
        }

        void save() {
            savedState = behavior.saveState();
            savedInputs = inputs.clone();
        }

        void goBack() {
            System.arraycopy(savedInputs, 0, inputs, 0, inputs.length);
            behavior.restoreState(savedState);
        }

        @Override
        public Value input(int pinIndex) {
            return inputs[pinIndex];
        }

        @Override
        public void drive(int pinIndex, Value value, long delay) {
            driven.add(now + "+" + delay + ": " + pinIndex + " = " + value);
        }

        @Override
        public void schedule(long delay, Runnable action) {
            throw new UnsupportedOperationException("a part that schedules its own actions is not checked here");
        }

        @Override
        public long now() {
            return now;
        }
    }
}
