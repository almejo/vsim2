package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import cl.almejo.vsim.ui.i18n.Messages;

/** The words the «Cartucho Game Boy» says on its face, in Propiedades and in the Problemas list. */
public final class GameBoyCartridgeTexts {

    /** The start of the Problemas list's sentences, one per cause. */
    private static final String PROBLEM_PREFIX = "gameBoyCartridge.problem.";

    private GameBoyCartridgeTexts() {
    }

    /** The Problemas list's sentence about {@code problem}, the part called {@code name}. */
    public static String sentence(GameBoyCartridgeProblem problem, String name) {
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name);
    }
}
