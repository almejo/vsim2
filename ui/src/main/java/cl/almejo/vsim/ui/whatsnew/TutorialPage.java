package cl.almejo.vsim.ui.whatsnew;

import java.util.Objects;
import java.util.Optional;

/**
 * One page of «Primeros pasos»: its number (from 1), the bundle keys of its title and text, the id of what
 * «Muéstrame dónde» points at ({@link NewsTargets}) and the scene «Pruébalo con este circuito» opens (a resource of
 * {@code /tutorial/}; none opens an empty circuit).
 */
record TutorialPage(int number, String titleKey, String textKey, String targetId, Optional<String> scene) {

    TutorialPage {
        Objects.requireNonNull(titleKey, "titleKey");
        Objects.requireNonNull(textKey, "textKey");
        Objects.requireNonNull(targetId, "targetId");
        Objects.requireNonNull(scene, "scene");
    }
}
