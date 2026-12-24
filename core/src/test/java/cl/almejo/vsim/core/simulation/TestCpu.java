package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.InstructionProgress;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.value.Value;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A CPU that is no SM83: one input, its clock, and instructions that take the cycles of {@code lengths}, over and over.
 * After {@code stopAfter} instructions (never when 0) the next edge stops it for good. All it tells the buttons is
 * {@link Behavior#instructionProgress()}.
 */
final class TestCpu implements Behavior {

    private record State(Value clock, int cycle, int instruction, long begun, boolean beganAtLastEdge,
                         boolean stopped) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return 40;
        }
    }

    private final int[] lengths;
    private final int stopAfter;
    private State state = new State(Value.ZERO, 0, -1, 0, false, false);

    private TestCpu(int[] lengths, int stopAfter) {
        this.lengths = lengths.clone();
        this.stopAfter = stopAfter;
    }

    static FlatComponent of(String id, int stopAfter, int... lengths) {
        ComponentType type = new ComponentType("test-cpu", ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("clk", 0, 1)), List.of(), parameters -> new TestCpu(lengths, stopAfter));
        return new FlatComponent(id, type, Map.of());
    }

    @Override
    public void initialize(BehaviorContext context) {
        state = new State(context.input(0), 0, -1, 0, false, false);
    }

    @Override
    public void inputChanged(BehaviorContext context, int pinIndex) {
        Value clock = context.input(0);
        boolean rose = state.clock().equals(Value.ZERO) && clock.equals(Value.ONE);
        state = new State(clock, state.cycle(), state.instruction(), state.begun(), state.beganAtLastEdge(),
                state.stopped());
        if (rose) {
            atEdge();
        }
    }

    private void atEdge() {
        boolean over = state.instruction() < 0 || state.cycle() >= lengths[state.instruction() % lengths.length];
        if (state.stopped() || over && stopAfter > 0 && state.begun() >= stopAfter) {
            state = new State(state.clock(), state.cycle(), state.instruction(), state.begun(), false, true);
        } else if (over) {
            state = new State(state.clock(), 1, state.instruction() + 1, state.begun() + 1, true, false);
        } else {
            state = new State(state.clock(), state.cycle() + 1, state.instruction(), state.begun(), false, false);
        }
    }

    @Override
    public Optional<InstructionProgress> instructionProgress() {
        return Optional.of(new InstructionProgress(state.begun(), state.beganAtLastEdge(), state.stopped()));
    }

    @Override
    public BehaviorState saveState() {
        return state;
    }

    @Override
    public void restoreState(BehaviorState saved) {
        state = (State) saved;
    }
}
