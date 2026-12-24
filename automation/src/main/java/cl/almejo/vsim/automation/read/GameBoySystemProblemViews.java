package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.simulation.GameBoySystemProblem;

/**
 * The English sentence the AI reads for a «Sistema Game Boy» problem; its kind and its row come from
 * {@link GameBoyProblemViews}.
 */
public final class GameBoySystemProblemViews {

    private GameBoySystemProblemViews() {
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
