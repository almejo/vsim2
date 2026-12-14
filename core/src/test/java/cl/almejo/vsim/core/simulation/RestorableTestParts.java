package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.ParameterSpec;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.value.Value;

import java.util.List;

/**
 * Small parts that save and restore their state, for the tests of the engine's restorable state (the real behaviours
 * get theirs in other tasks of «volver atrás»).
 */
final class RestorableTestParts {

    /** A clock of period 4 (2 low, 2 high) that keeps itself alive with a scheduled lambda, as the real Clock. */
    static final String CLOCK = "test-restorable-clock";
    /** A 4-bit counter of the rising edges of its input, with delay 1. */
    static final String COUNTER = "test-restorable-counter";
    /** A switch whose click reaches its output after {@link #SLOW_DELAY} units. */
    static final String SLOW_SWITCH = "test-restorable-slow-switch";
    /** A part that asks to pause at t = {@link #PAUSE_TIME}. */
    static final String PAUSER = "test-restorable-pauser";

    static final int SLOW_DELAY = 3;
    static final int PAUSE_TIME = 5;
    static final int COUNTER_WIDTH = 4;
    private static final int CLOCK_HALF_PERIOD = 2;

    private RestorableTestParts() {
    }

    static ComponentTypeRegistry registry() {
        ComponentTypeRegistry registry = new ComponentTypeRegistry();
        registry.register(new ComponentType(CLOCK, ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.output("out", 2, 1)), List.of(), parameters -> new ClockPart()));
        registry.register(new ComponentType(COUNTER, ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("clock", 0, 1), PinSpec.output("count", 2, 1, COUNTER_WIDTH)), List.of(),
                parameters -> new CounterPart()));
        registry.register(new ComponentType(SLOW_SWITCH, ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.output("out", 2, 1)), List.of(ParameterSpec.integer("delay", 1, 1, 100)),
                parameters -> new SlowSwitchPart()));
        registry.register(new ComponentType(PAUSER, ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("in", 0, 1)), List.of(), parameters -> new PauserPart()));
        return registry;
    }

    /** The saved state of a part that keeps one value. */
    record ValueState(Value value) implements BehaviorState {
        @Override
        public long estimatedBytes() {
            return Long.BYTES;
        }
    }

    /** The saved state of {@link CounterPart}. */
    record CounterState(int count, Value previousClock) implements BehaviorState {
        @Override
        public long estimatedBytes() {
            return Long.BYTES * 2;
        }
    }

    private static final class ClockPart implements Behavior {

        private Value state = Value.ZERO;

        @Override
        public void initialize(BehaviorContext context) {
            context.drive(0, state, 0);
            context.schedule(CLOCK_HALF_PERIOD, () -> toggle(context));
        }

        private void toggle(BehaviorContext context) {
            state = state.not();
            context.drive(0, state, 0);
            context.schedule(CLOCK_HALF_PERIOD, () -> toggle(context));
        }

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
        }

        @Override
        public VisibleState visibleState() {
            return new VisibleState.ClockState(state);
        }

        @Override
        public BehaviorState saveState() {
            return new ValueState(state);
        }

        @Override
        public void restoreState(BehaviorState saved) {
            state = ((ValueState) saved).value();
        }
    }

    private static final class CounterPart implements Behavior {

        private int count;
        private Value previousClock = Value.HIGH_IMPEDANCE;

        @Override
        public void initialize(BehaviorContext context) {
            previousClock = context.input(0);
            context.drive(1, Value.of(COUNTER_WIDTH, count), 0);
        }

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
            Value clock = context.input(0);
            if (previousClock.equals(Value.ZERO) && clock.equals(Value.ONE)) {
                count = (count + 1) % (1 << COUNTER_WIDTH);
                context.drive(1, Value.of(COUNTER_WIDTH, count), 1);
            }
            previousClock = clock;
        }

        @Override
        public BehaviorState saveState() {
            return new CounterState(count, previousClock);
        }

        @Override
        public void restoreState(BehaviorState saved) {
            CounterState state = (CounterState) saved;
            count = state.count();
            previousClock = state.previousClock();
        }
    }

    private static final class SlowSwitchPart implements Behavior {

        private Value value = Value.ZERO;

        @Override
        public void initialize(BehaviorContext context) {
            context.drive(0, value, 0);
        }

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
        }

        @Override
        public boolean isInteractive() {
            return true;
        }

        @Override
        public void interact(BehaviorContext context) {
            value = value.not();
            context.drive(0, value, SLOW_DELAY);
        }

        @Override
        public BehaviorState saveState() {
            return new ValueState(value);
        }

        @Override
        public void restoreState(BehaviorState saved) {
            value = ((ValueState) saved).value();
        }
    }

    private static final class PauserPart implements Behavior {

        @Override
        public void initialize(BehaviorContext context) {
            context.schedule(PAUSE_TIME, () -> context.requestPause("test.pause", List.of()));
        }

        @Override
        public void inputChanged(BehaviorContext context, int pinIndex) {
        }
    }
}
