package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.ui.i18n.Messages;

/** The words the «Sonido Game Boy» says on its face, in «Propiedades» and in the Problemas list. */
public final class GameBoySoundTexts {

    /** The start of the Problemas list's sentences, one per cause. */
    private static final String PROBLEM_PREFIX = "gameBoySound.problem.";

    private GameBoySoundTexts() {
    }

    /** The Problemas list's sentence for {@code problem} on the part called {@code name}. */
    public static String sentence(GameBoySoundProblem problem, String name) {
        return Messages.format(PROBLEM_PREFIX + problem.cause().name(), name);
    }
}
