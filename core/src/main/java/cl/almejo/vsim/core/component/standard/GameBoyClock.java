package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.value.Value;

import java.util.Optional;

/**
 * The CLK pin of a Game Boy part that acts on its rising edge: the edges, and whether something drives it with neither
 * a 0 nor a 1, which is a warning of the part.
 */
final class GameBoyClock {

    private final ClockEdgeDetector edge = ClockEdgeDetector.forEdge(StandardParameters.RISING);
    private final int pin;
    private boolean undefined;

    GameBoyClock(int pin) {
        this.pin = pin;
    }

    void start(BehaviorContext context) {
        edge.start(context.input(pin));
        undefined = GameBoyBusPins.isUndefinedClock(context, pin);
    }

    /** See {@code Behavior.ignoredStep}: the clean fall of CLK changes nothing. */
    Optional<ClockStep> ignoredStep(int pinIndex) {
        return edge.ignoredStep(pinIndex, pin);
    }

    /** Reads whether CLK is undefined now; true when that changed since the last reading. */
    boolean readUndefined(BehaviorContext context) {
        boolean now = GameBoyBusPins.isUndefinedClock(context, pin);
        boolean changed = now != undefined;
        undefined = now;
        return changed;
    }

    /** Takes CLK's new value: true on a rising edge. */
    boolean rose(BehaviorContext context) {
        return edge.step(context.input(pin));
    }

    boolean undefined() {
        return undefined;
    }

    Value previousClock() {
        return edge.previousClock();
    }

    void restore(Value previousClock, boolean wasUndefined) {
        edge.restorePreviousClock(previousClock);
        undefined = wasUndefined;
    }
}
