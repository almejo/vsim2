package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;

/**
 * The English sentence the AI reads for a «Video Game Boy» problem; its kind and its row come from
 * {@link GameBoyProblemViews}.
 */
public final class GameBoyVideoProblemViews {

    private GameBoyVideoProblemViews() {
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
