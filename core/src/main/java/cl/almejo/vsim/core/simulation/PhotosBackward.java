package cl.almejo.vsim.core.simulation;

import java.util.function.BooleanSupplier;

/**
 * The photos of a history taken from the newest back, for whoever re-simulates its spans in that order («Play hacia
 * atrás», the search for a net's previous change): each one is rebuilt from the one after it, so going over all of
 * them costs one rebuilding per photo, and only one is held whole. Simulation thread only.
 */
final class PhotosBackward {

    private final EngineHistory history;
    private int index;
    private EngineHistory.Checkpoint photo;

    /** At the newest photo of {@code history}. */
    PhotosBackward(EngineHistory history) {
        this.history = history;
        this.index = history.photoCount() - 1;
        this.photo = history.newestPhoto();
    }

    /** Goes back to photo {@code target} (nowhere when it is there); false when the time ran out on the way. */
    boolean goBackTo(int target, BooleanSupplier timeLeft) {
        while (index > target) {
            index--;
            photo = history.olderPhoto(index, photo);
            if (!timeLeft.getAsBoolean()) {
                return false;
            }
        }
        return true;
    }

    /** The photo it is at. */
    EngineHistory.Checkpoint photo() {
        return photo;
    }
}
