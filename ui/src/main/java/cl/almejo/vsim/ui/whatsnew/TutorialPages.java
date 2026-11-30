package cl.almejo.vsim.ui.whatsnew;

import java.util.List;
import java.util.Optional;

/** The five pages of «Primeros pasos», in order. */
final class TutorialPages {

    /** Where the tutorial's resources are: the scenes «Pruébalo» opens and the pictures. */
    static final String RESOURCES = "/tutorial/";

    /** Why «Muéstrame dónde» is off: the palette is folded, the simulation buttons do not fit, anything else. */
    private static final String PALETTE_HIDDEN = "tutorial.where.palette";
    private static final String TOOLBAR_HIDDEN = "tutorial.where.toolbar";
    private static final String MISSING = "tutorial.where.missing";

    static final List<TutorialPage> ALL = List.of(
            page(1, NewsTargets.PALETTE, PALETTE_HIDDEN, Optional.empty(), Optional.empty()),
            page(2, NewsTargets.CANVAS, MISSING, Optional.of("step-2.vsim"), Optional.empty()),
            page(3, NewsTargets.TOOLBAR_SIMULATION, TOOLBAR_HIDDEN, Optional.of("step-3.vsim"), Optional.empty()),
            page(4, NewsTargets.MENU_PREFIX + "logic", MISSING, Optional.of("step-3.vsim"),
                    Optional.of("simulation.truthTable")),
            page(5, NewsTargets.MENU_PREFIX + "file", MISSING, Optional.of("step-3.vsim"), Optional.empty()));

    private TutorialPages() {
    }

    /** The page {@code number}, from 1. */
    static TutorialPage of(int number) {
        return ALL.get(number - 1);
    }

    /** The bundle key of the short name of page {@code number}, the label under its circle in the step bar. */
    static String shortKey(int number) {
        return "tutorial.page" + number + ".short";
    }

    private static TutorialPage page(int number, String targetId, String hiddenReasonKey, Optional<String> scene,
                                    Optional<String> thenOpens) {
        return new TutorialPage("tutorial.page" + number + ".title", "tutorial.page" + number + ".text",
                targetId, hiddenReasonKey, scene, thenOpens);
    }
}
