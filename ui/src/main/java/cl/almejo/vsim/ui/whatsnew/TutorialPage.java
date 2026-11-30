package cl.almejo.vsim.ui.whatsnew;

import java.util.Objects;
import java.util.Optional;

/**
 * One page of «Primeros pasos»: the bundle keys of its title and text, the id of what
 * «Muéstrame dónde» points at ({@link NewsTargets}), the bundle key of why that is off when its target does not show,
 * the scene «Pruébalo con este circuito» opens (a resource of
 * {@code /tutorial/}; none opens an empty circuit) and, when «Pruébalo» also opens an action of the tab it loads,
 * that action's shortcut catalog id.
 */
record TutorialPage(String titleKey, String textKey, String targetId, String hiddenReasonKey, Optional<String> scene,
                    Optional<String> thenOpens) {

    TutorialPage {
        Objects.requireNonNull(titleKey, "titleKey");
        Objects.requireNonNull(textKey, "textKey");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(hiddenReasonKey, "hiddenReasonKey");
        Objects.requireNonNull(scene, "scene");
        Objects.requireNonNull(thenOpens, "thenOpens");
    }
}
