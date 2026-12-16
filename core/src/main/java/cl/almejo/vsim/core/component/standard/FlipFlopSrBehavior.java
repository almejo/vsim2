package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorContext;

import java.util.Optional;

/**
 * SR flip-flop: pins S, R, clock, Q, Q̅. On a falling edge: S R = 00 holds, 01 resets, 10 sets, and 11 is the
 * forbidden state, shown as Q = Q̅ = 0 (what a NOR latch shows) until an edge with a valid combination; 00 holds it
 * too. S or R undefined (Z, unconnected or a conflict) at the edge leaves both outputs in Z.
 */
final class FlipFlopSrBehavior extends ClockedFlipFlopBehavior {

    static final int SET = 0;
    static final int RESET = 1;
    static final int CLOCK = 2;
    static final int OUTPUT = 3;
    static final int NOT_OUTPUT = 4;

    FlipFlopSrBehavior(int delay, boolean clearAndPreset) {
        super(CLOCK, OUTPUT, NOT_OUTPUT, AsyncPins.from(clearAndPreset, NOT_OUTPUT + 1), delay);
    }

    @Override
    Optional<Outputs> next(BehaviorContext context, Outputs before) {
        return nextOf(FlipFlopType.SET_RESET, context, before, SET);
    }
}
