package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.simulation.GameBoySystemProblem;

/**
 * A «Sistema Game Boy» row of the Problemas list for the AI: kind {@code GAME_BOY_SYSTEM_<CAUSE>}, a warning pointed at
 * the part, with an English sentence.
 */
public final class GameBoySystemProblemViews {

    private GameBoySystemProblemViews() {
    }

    static String kindOf(GameBoySystemProblem problem) {
        return "GAME_BOY_SYSTEM_" + problem.cause().name();
    }

    static ProblemView view(ReadSource source, GameBoySystemProblem problem) {
        ProblemReferences references = new ProblemReferences(source);
        references.element(problem.componentId());
        return references.view(kindOf(problem), problem.isWarning(), problem.netId(), sentence(problem));
    }

    /** What the AI reads about the warning; it lasts while the input stays undefined. */
    static String sentence(GameBoySystemProblem problem) {
        return switch (problem.cause()) {
            case UNDEFINED_CLOCK -> "A Game Boy system's CLK is Z or in conflict, so there are no edges";
            case UNDEFINED_RESET -> "A Game Boy system's RST was not 0 or 1 at the last edge, so it did not reset";
            case UNDEFINED_ACCESS -> "A Game Boy system's RD or WR was undefined, or A was while RD or WR asked for an"
                    + " access, at the last edge: it made no access";
        };
    }
}
