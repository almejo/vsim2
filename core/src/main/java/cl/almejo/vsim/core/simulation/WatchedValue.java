package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.value.Value;

import java.util.Set;
import java.util.function.Predicate;

/**
 * What a {@link ChangeRequest} watches on the engine, which {@link NetChangeSearch} and {@link PreviousNetChange} look
 * at without knowing whether it is a wire or a CPU part. Simulation thread only.
 */
sealed interface WatchedValue {

    static WatchedValue of(SimulationEngine engine, ChangeRequest request) {
        return switch (request) {
            case NetChangeRequest net -> new OfNet(engine, net.netId());
            case InstructionRequest instruction -> new OfCpu(engine, instruction.componentId());
        };
    }

    /** Whether the circuit has what is watched. */
    boolean exists();

    /** The value where the engine is, compared with {@code equals}. */
    Object read();

    /** Whether nothing will ever change it again, which ends a search forward. */
    default boolean stopped() {
        return false;
    }

    /**
     * Which of the changes before where the engine is now the search backward wants, told by the value after the
     * change. Asked once, before the engine goes back.
     */
    Predicate<Object> wantedBackward();

    /** {@code value}, one {@link #read} gave, as a report tells it. */
    Value shown(Object value);

    /** Adds to {@code changedNets} the net watched, when it is one. */
    default void addNetTo(Set<String> changedNets) {
    }

    /** A net's value: every change counts. */
    record OfNet(SimulationEngine engine, String netId) implements WatchedValue {

        @Override
        public boolean exists() {
            return engine.hasNet(netId);
        }

        @Override
        public Object read() {
            return engine.netValue(netId);
        }

        @Override
        public Predicate<Object> wantedBackward() {
            return after -> true;
        }

        @Override
        public Value shown(Object value) {
            return (Value) value;
        }

        @Override
        public void addNetTo(Set<String> changedNets) {
            changedNets.add(netId);
        }
    }

    /** How many instructions a CPU part has begun. It only grows. A report has no value to tell of it. */
    record OfCpu(SimulationEngine engine, String componentId) implements WatchedValue {

        @Override
        public boolean exists() {
            return engine.instructionProgress(componentId).isPresent();
        }

        private InstructionProgress progress() {
            return engine.instructionProgress(componentId).orElseThrow();
        }

        @Override
        public Object read() {
            return progress().begun();
        }

        @Override
        public boolean stopped() {
            return progress().stopped();
        }

        /** The newest beginning before the CPU's last edge: one made at that edge is skipped. */
        @Override
        public Predicate<Object> wantedBackward() {
            InstructionProgress now = progress();
            long wanted = now.beganAtLastEdge() ? now.begun() - 1 : now.begun();
            return after -> (Long) after <= wanted;
        }

        @Override
        public Value shown(Object value) {
            return Value.HIGH_IMPEDANCE;
        }
    }
}
