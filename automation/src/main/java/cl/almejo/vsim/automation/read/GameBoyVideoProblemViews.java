package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;

/**
 * A «Video Game Boy» row of the Problemas list for the AI: kind {@code GAME_BOY_VIDEO_<CAUSE>}, a warning pointed at
 * the part, with an English sentence and the first address it happened at.
 */
public final class GameBoyVideoProblemViews {

    private GameBoyVideoProblemViews() {
    }

    static String kindOf(GameBoyVideoProblem problem) {
        return "GAME_BOY_VIDEO_" + problem.cause().name();
    }

    static ProblemView view(ReadSource source, GameBoyVideoProblem problem) {
        ProblemReferences references = new ProblemReferences(source);
        references.element(problem.componentId());
        return references.view(kindOf(problem), problem.isWarning(), problem.netId(), sentence(problem));
    }

    /** What the AI reads about the warning; only the first time of each kind is told, until a reset. */
    static String sentence(GameBoyVideoProblem problem) {
        String where = String.format(" at address %04X", problem.address());
        return switch (problem.cause()) {
            case BLOCKED_ACCESS -> "A Game Boy video blocked a processor access" + where + " (VRAM in mode 3, OAM in"
                    + " modes 2 and 3 or during the DMA): the read gave FF or the write was lost; only the first one"
                    + " is reported";
            case DMA_UNANSWERED -> "The DMA of a Game Boy video read an address nobody answered (DI is Z)" + where
                    + ": it stored FF";
            case DMA_UNDEFINED -> "The DMA of a Game Boy video read DI in conflict or undefined" + where
                    + ": it stored FF";
            case SCREEN_OFF_OUTSIDE_VERTICAL_BLANK -> "A Game Boy video's screen was turned off outside vertical"
                    + " blank (a write to LCDC" + where + "): it works here, but may damage real hardware";
        };
    }
}
