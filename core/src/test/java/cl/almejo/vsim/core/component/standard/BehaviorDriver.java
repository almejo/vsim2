package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;

/**
 * Runs one behaviour with no engine: a fake {@link BehaviorContext} whose inputs a test (or a random script) sets,
 * with a queue of the actions the behaviour scheduled. For the tests of «volver atrás» that save and restore a
 * behaviour's state directly, without the scheduler (the engine restore is tested with the engine).
 */
final class BehaviorDriver implements BehaviorContext {

    /** One action the behaviour scheduled, run in time order (and in scheduling order at one time). */
    private record Scheduled(long time, long sequence, Runnable action) {
    }

    /** Cuts a clock that reschedules itself for ever. */
    private static final int MAXIMUM_ACTIONS_PER_ADVANCE = 1_000;

    private final ComponentType type;
    private final Behavior behavior;
    private final Value[] inputs;
    private final PriorityQueue<Scheduled> queue = new PriorityQueue<>(
            (first, second) -> first.time() != second.time() ? Long.compare(first.time(), second.time())
                    : Long.compare(first.sequence(), second.sequence()));
    private long now;
    private long sequence;

    /** A started behaviour of {@code type} built with its default parameters plus {@code parameters}. */
    BehaviorDriver(ComponentType type, Map<String, Object> parameters) {
        this.type = type.specializedFor(parameters);
        this.behavior = this.type.createBehavior(parameters);
        this.inputs = new Value[this.type.pinCount()];
        for (int pinIndex = 0; pinIndex < inputs.length; pinIndex++) {
            inputs[pinIndex] = Value.highImpedance(width(pinIndex));
        }
        behavior.initialize(this);
    }

    Behavior behavior() {
        return behavior;
    }

    int pinCount() {
        return inputs.length;
    }

    boolean isInput(int pinIndex) {
        return type.pin(pinIndex).isInput();
    }

    int width(int pinIndex) {
        int width = type.pin(pinIndex).width();
        return width == PinSpec.ADAPTIVE_WIDTH ? 1 : width;
    }

    /** Sets input {@code pinIndex} and, when it is a change, tells the behaviour, as the engine does. */
    BehaviorDriver set(int pinIndex, Value value) {
        if (value.equals(inputs[pinIndex])) {
            return this;
        }
        inputs[pinIndex] = value;
        behavior.inputChanged(this, pinIndex);
        return this;
    }

    BehaviorDriver set(int pinIndex, long bits) {
        return set(pinIndex, Value.of(width(pinIndex), bits));
    }

    /** Runs what the behaviour scheduled up to {@code duration} units from now. */
    BehaviorDriver advance(long duration) {
        long until = now + duration;
        int actions = 0;
        while (!queue.isEmpty() && queue.peek().time() <= until && actions < MAXIMUM_ACTIONS_PER_ADVANCE) {
            Scheduled next = queue.poll();
            now = next.time();
            next.action().run();
            actions++;
        }
        now = until;
        return this;
    }

    /** Sets every input pin to 0, so that none starts undefined (an undefined control input blocks most blocks). */
    BehaviorDriver defineInputs() {
        for (int pinIndex = 0; pinIndex < pinCount(); pinIndex++) {
            if (isInput(pinIndex)) {
                set(pinIndex, 0L);
            }
        }
        return this;
    }

    /**
     * A few random steps: each sets some input pins to a random value (a defined one, or sometimes Z) and lets time
     * pass, so clocks, edges, loads and samples happen. The same {@code seed} gives the same script.
     */
    BehaviorDriver randomSteps(long seed, int steps) {
        Random random = new Random(seed);
        List<Integer> pins = new ArrayList<>();
        for (int pinIndex = 0; pinIndex < pinCount(); pinIndex++) {
            if (isInput(pinIndex)) {
                pins.add(pinIndex);
            }
        }
        for (int step = 0; step < steps && !pins.isEmpty(); step++) {
            int pinIndex = pins.get(random.nextInt(pins.size()));
            int width = width(pinIndex);
            Value value = switch (random.nextInt(8)) {
                case 0 -> random.nextInt(4) == 0 ? Value.highImpedance(width) : Value.of(width, 1L);
                case 1, 2 -> Value.of(width, 0L);
                case 3 -> Value.of(width, Value.maskFor(width));
                default -> Value.of(width, random.nextLong() & Value.maskFor(width));
            };
            set(pinIndex, value);
            advance(1 + random.nextInt(200));
        }
        return this;
    }

    @Override
    public Value input(int pinIndex) {
        return inputs[pinIndex];
    }

    @Override
    public void drive(int pinIndex, Value value, long delay) {
        // Nothing reads the outputs here: the state under test is the behaviour's own.
    }

    @Override
    public void schedule(long delay, Runnable action) {
        queue.add(new Scheduled(now + delay, sequence++, action));
    }

    @Override
    public long now() {
        return now;
    }
}
