package cl.almejo.vsim.automation.read;

import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.GameBoyPartProblem;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;

/**
 * A row of the Problemas list for the AI from any Game Boy block: kind {@code GAME_BOY_<BLOCK>_<CAUSE>}, pointed at the
 * part, with the English sentence of its block ({@code GameBoy<Block>ProblemViews.sentence}).
 */
public final class GameBoyProblemViews {

    private GameBoyProblemViews() {
    }

    static String kindOf(GameBoyPartProblem problem) {
        return "GAME_BOY_" + problem.block().name() + "_" + problem.cause().name();
    }

    static ProblemView view(ReadSource source, GameBoyPartProblem problem) {
        ProblemReferences references = new ProblemReferences(source);
        references.element(problem.componentId());
        return references.view(kindOf(problem), problem.isWarning(), problem.netId(), sentence(problem));
    }

    /** What the AI reads about the problem, in its block's words. */
    static String sentence(GameBoyPartProblem problem) {
        return switch (problem) {
            case GameBoyCoreProblem core -> GameBoyCoreProblemViews.sentence(core);
            case GameBoyVideoProblem video -> GameBoyVideoProblemViews.sentence(video);
            case GameBoySystemProblem system -> GameBoySystemProblemViews.sentence(system);
            case GameBoyCartridgeProblem cartridge -> GameBoyCartridgeProblemViews.sentence(cartridge);
            case GameBoySoundProblem sound -> GameBoySoundProblemViews.sentence(sound);
        };
    }
}
