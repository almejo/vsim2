package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;

/**
 * A «Núcleo Game Boy (SM83)» row of the Problemas list for the AI: kind {@code GAME_BOY_CORE_<CAUSE>}, pointed at the
 * part, with an English sentence about why it stopped or which input it could not read.
 */
public final class GameBoyCoreProblemViews {

    private static final String RESET_AGAIN = "; a reset starts it again";

    private GameBoyCoreProblemViews() {
    }

    static String kindOf(GameBoyCoreProblem problem) {
        return "GAME_BOY_CORE_" + problem.cause().name();
    }

    static ProblemView view(ReadSource source, GameBoyCoreProblem problem) {
        ProblemReferences references = new ProblemReferences(source);
        references.element(problem.componentId());
        return references.view(kindOf(problem), problem.isWarning(), problem.netId(), sentence(problem));
    }

    /** What the AI reads about a core that stopped or read an input it cannot use. */
    static String sentence(GameBoyCoreProblem problem) {
        String where = problem.hasAddress() ? String.format(" at address %04X", problem.address()) : "";
        return switch (problem.cause()) {
            case ILLEGAL_OPCODE -> "A Game Boy core stopped: it met an opcode the SM83 does not have" + where
                    + "; a reset (RST = 1 at a clock edge) starts it again";
            case UNANSWERED_READ -> "A Game Boy core stopped: nobody answered its read (DI is Z)" + where
                    + RESET_AGAIN + ", or the parameter \"" + GameBoyCoreTypes.UNANSWERED_READ + "\" set to \""
                    + GameBoyCoreTypes.READ_FF + "\" reads FF instead";
            case CONFLICT_READ -> "A Game Boy core stopped: two drivers disagree on DI in its read" + where
                    + RESET_AGAIN;
            case UNDEFINED_READ -> "A Game Boy core stopped: DI was undefined in its read" + where + RESET_AGAIN;
            case BUS_DURING_DMA -> "A Game Boy core stopped: it used the bus while the video's DMA owned it" + where
                    + " (during DMA only its high RAM at FF80-FFFE is reachable, and only with the parameter \""
                    + GameBoyCoreTypes.INTERNAL_HIGH_RAM + "\" set to \"" + GameBoyCoreTypes.YES + "\")"
                    + RESET_AGAIN + ", or the parameter \"" + GameBoyCoreTypes.UNANSWERED_READ + "\" set to \""
                    + GameBoyCoreTypes.READ_FF + "\" reads FF and loses the writes instead";
            case BUS_DURING_DMA_LOST -> "A Game Boy core used the bus while the video's DMA owned it" + where
                    + ": the read gave FF or the write was lost, and it went on (the first such access is listed)";
            case UNDEFINED_DMA -> "The DMA of a Game Boy core is not 0 or 1: it counted as 0, so the core kept the bus";
            case UNDEFINED_CLOCK -> "The CLK of a Game Boy core is driven Z or in conflict: it is never a clock edge";
            case UNDEFINED_RESET -> "The RST of a Game Boy core was not 0 or 1 at the last edge: it did not reset";
            case UNDEFINED_INTERRUPTS -> "The IRQ of a Game Boy core was not all 0s and 1s at the last edge: no"
                    + " interrupt was taken";
        };
    }
}
