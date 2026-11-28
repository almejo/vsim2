package cl.almejo.vsim.ui.minimap;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The problems of a canvas with their place on it, worked out again only when the problems or the content's revision
 * change. While a clock runs the engine publishes a new snapshot many times a second with the same problems: they are
 * compared by {@code equals} (as the canvas does before it repaints) and the same list comes back, so the arrows,
 * which check it by identity, do not recompute {@link OffView} on every frame. EDT only.
 *
 * @param <P> the problems as the canvas has them (the simulation's {@code Problem}s)
 */
final class LocatedProblems<P> {

    private List<P> locatedFrom = List.of();
    private long locatedAtRevision = -1;
    private List<MapProblem> located = List.of();

    /**
     * {@code problems} located with {@code locate}, the ones with no place left out; the same instance as last time
     * while {@code problems} are equal to the last ones and {@code revision} is the same.
     */
    List<MapProblem> of(List<P> problems, long revision, Function<P, Optional<MapProblem>> locate) {
        Objects.requireNonNull(problems, "problems");
        if (revision != locatedAtRevision || !problems.equals(locatedFrom)) {
            located = problems.stream().map(locate).flatMap(Optional::stream).toList();
            locatedFrom = List.copyOf(problems);
            locatedAtRevision = revision;
        }
        return located;
    }
}
