package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.BehaviorContext;

import java.util.Optional;

/**
 * JK flip-flop: pins J, K, clock, Q, Q̅. On a falling edge: J K = 00 holds, 01 resets, 10 sets, 11 toggles. J or K
 * undefined (Z, unconnected or a conflict) at the edge leaves both outputs in Z.
 */
final class FlipFlopJkBehavior extends ClockedFlipFlopBehavior {

    static final int JAY = 0;
    static final int KAY = 1;
    static final int CLOCK = 2;
    static final int OUTPUT = 3;
    static final int NOT_OUTPUT = 4;

    FlipFlopJkBehavior(int delay, boolean clearAndPreset) {
        super(CLOCK, OUTPUT, NOT_OUTPUT, AsyncPins.from(clearAndPreset, NOT_OUTPUT + 1), delay);
    }

    @Override
    Optional<Outputs> next(BehaviorContext context, Outputs before) {
        return nextOf(FlipFlopType.JK, context, before, JAY);
    }
}
