package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.BehaviorState;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What every flip-flop shares (D, JK, T, SR): it acts only on the clock's falling edge (ONE to ZERO; a clock that goes
 * through Z gives no edge), starts at Q = 0 and Q̅ = 1 (power-on reset, as in teaching simulators, so a toggle or a
 * ripple counter starts), and drives both outputs {@code delay} after the edge. Each kind only says, in
 * {@link #next}, what its outputs become at an edge.
 *
 * <p>With «CLR y PRE» on, two asynchronous inputs (active high, unconnected reads 0) act at once, without a clock:
 * CLR = 1 forces Q = 0, PRE = 1 forces Q = 1, CLR wins over PRE, and a falling edge is ignored while either is held.
 * Releasing them leaves Q as it was. The outputs change {@code delay} after the input, as after an edge.
 */
abstract sealed class ClockedFlipFlopBehavior implements Behavior
        permits FlipFlopDataBehavior, FlipFlopJkBehavior, FlipFlopTBehavior, FlipFlopSrBehavior {

    /** The two outputs; normally complementary, but the SR forbidden state has both at 0. */
    record Outputs(Value output, Value notOutput) {

        static final Outputs POWER_ON = new Outputs(Value.ZERO, Value.ONE);
        /** Q = 1 and Q̅ = 0. */
        static final Outputs SET = new Outputs(Value.ONE, Value.ZERO);
        /** Both outputs in Z: an input was undefined at the edge. */
        static final Outputs UNDEFINED = new Outputs(Value.HIGH_IMPEDANCE, Value.HIGH_IMPEDANCE);
        /** The SR forbidden state, what a NOR latch shows: both outputs at 0. */
        static final Outputs FORBIDDEN = new Outputs(Value.ZERO, Value.ZERO);

        /** Q = {@code output} and Q̅ its complement (Z when Q is not a defined bit). */
        static Outputs of(Value output) {
            if (output.equals(Value.ZERO)) {
                return POWER_ON;
            }
            if (output.equals(Value.ONE)) {
                return SET;
            }
            return new Outputs(output, output.isFullyDefined() ? output.not() : Value.HIGH_IMPEDANCE);
        }
    }

    /** {@code notOutputPin} of a flip-flop without Q̅ (a D flip-flop with «Mostrar Q̅» off). */
    static final int NO_PIN = -1;
    /** The pin indices of «CLR y PRE»: {@link #NO_PIN} for both when the option is off. */
    record AsyncPins(int clear, int preset) {

        static final AsyncPins NONE = new AsyncPins(NO_PIN, NO_PIN);

        /** CLR and PRE are the two pins that start at {@code firstIndex}, in that order, when {@code enabled}. */
        static AsyncPins from(boolean enabled, int firstIndex) {
            return enabled ? new AsyncPins(firstIndex, firstIndex + 1) : NONE;
        }
    }

    private final int clockPin;
    private final int outputPin;
    private final int notOutputPin;
    private final AsyncPins asyncPins;
    private final int delay;
    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.FALLING);
    private Outputs current = Outputs.POWER_ON;
    /** It goes on from the flip-flop it replaces ({@link #adoptStateFrom}): it does not start again. */
    private boolean adopted;

    ClockedFlipFlopBehavior(int clockPin, int outputPin, int notOutputPin, AsyncPins asyncPins, int delay) {
        this.clockPin = clockPin;
        this.outputPin = outputPin;
        this.notOutputPin = notOutputPin;
        this.asyncPins = asyncPins;
        this.delay = delay;
    }

    /** The outputs after a falling edge, given the ones before it; empty to keep them («hold»). */
    abstract Optional<Outputs> next(BehaviorContext context, Outputs before);

    /** {@code input} as a bit, empty when it is Z (unconnected) or a conflict. */
    static Optional<Boolean> bit(Value input) {
        return input.isFullyDefined() ? Optional.of(input.bits() != 0L) : Optional.empty();
    }

    /**
     * The outputs after {@code action} at the edge, given the ones before it; empty for a hold. The type's table
     * ({@link FlipFlopType#actionFor}) says the action, this turns it into what is driven.
     */
    static Optional<Outputs> outputsAfter(EdgeAction action, Outputs before) {
        return switch (action) {
            case HOLD -> Optional.empty();
            case RESET -> Optional.of(Outputs.POWER_ON);
            case SET -> Optional.of(Outputs.SET);
            case TOGGLE -> Optional.of(toggled(before));
            case FORBIDDEN -> Optional.of(Outputs.FORBIDDEN);
        };
    }

    /**
     * The outputs after the edge of a flip-flop of {@code type} whose data pins are {@code firstPin} and the next
     * ones: both in Z when a data pin is undefined, otherwise what the type's table says.
     */
    static Optional<Outputs> nextOf(FlipFlopType type, BehaviorContext context, Outputs before, int firstPin) {
        List<Boolean> data = new ArrayList<>();
        for (int offset = 0; offset < type.dataPins().size(); offset++) {
            Optional<Boolean> dataBit = bit(context.input(firstPin + offset));
            if (dataBit.isEmpty()) {
                return Optional.of(Outputs.UNDEFINED);
            }
            data.add(dataBit.get());
        }
        return outputsAfter(type.actionFor(data), before);
    }

    /** The outputs after a toggle: Q inverted, or both in Z when Q was not a defined bit. */
    static Outputs toggled(Outputs before) {
        return before.output().isFullyDefined() ? Outputs.of(before.output().not()) : Outputs.UNDEFINED;
    }

    @Override
    public final void initialize(BehaviorContext context) {
        if (!adopted) {
            edge.start(context.input(clockPin));
        }
        adopted = false;
        // Power-on reset: Q is 0 and Q̅ is 1 before the first falling edge (an unconnected input still reads Z).
        drive(context, current, 0);
        applyAsync(context);
    }

    /**
     * No property of a flip-flop («Mostrar Q̅», «CLR y PRE», «Retardo») changes the bit it holds: it keeps it. A change
     * still on its way to Q arrives at once.
     */
    @Override
    public final void adoptStateFrom(Behavior previous) {
        if (previous instanceof ClockedFlipFlopBehavior flipFlop) {
            restoreState(flipFlop.saveState());
            adopted = true;
        }
    }

    @Override
    public final Optional<ClockStep> ignoredStep(int pinIndex) {
        return edge.ignoredStep(pinIndex, clockPin);
    }

    @Override
    public final void inputChanged(BehaviorContext context, int pinIndex) {
        if (pinIndex == asyncPins.clear() || pinIndex == asyncPins.preset()) {
            applyAsync(context);
            return;
        }
        if (pinIndex != clockPin) {
            return;
        }
        boolean fallingEdge = edge.step(context.input(clockPin));
        if (!fallingEdge || isHeld(context, asyncPins.clear()) || isHeld(context, asyncPins.preset())) {
            return;
        }
        next(context, current).ifPresent(outputs -> {
            current = outputs;
            drive(context, outputs, delay);
        });
    }

    /** What a flip-flop keeps between events: the last clock value and its outputs. */
    record State(Value previousClock, Outputs current) implements BehaviorState {

        @Override
        public long estimatedBytes() {
            return 3 * ValueState.VALUE_BYTES;
        }
    }

    @Override
    public final BehaviorState saveState() {
        return new State(edge.previousClock(), current);
    }

    @Override
    public final void restoreState(BehaviorState saved) {
        State state = (State) saved;
        edge.restorePreviousClock(state.previousClock());
        current = state.current();
    }

    /** Whether the asynchronous input at {@code pin} is a defined 1 (never for {@link #NO_PIN}). */
    private static boolean isHeld(BehaviorContext context, int pin) {
        return pin != NO_PIN && context.input(pin).equals(Value.ONE);
    }

    /** Forces the outputs while CLR (first) or PRE is held; with neither held, Q stays as it was. */
    private void applyAsync(BehaviorContext context) {
        Outputs forced;
        if (isHeld(context, asyncPins.clear())) {
            forced = Outputs.POWER_ON;
        } else if (isHeld(context, asyncPins.preset())) {
            forced = Outputs.SET;
        } else {
            return;
        }
        current = forced;
        drive(context, forced, delay);
    }

    private void drive(BehaviorContext context, Outputs outputs, int after) {
        context.drive(outputPin, outputs.output(), after);
        if (notOutputPin != NO_PIN) {
            context.drive(notOutputPin, outputs.notOutput(), after);
        }
    }
}
