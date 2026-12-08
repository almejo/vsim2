package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class LocatedProblemsTest {

    private final LocatedProblems<String> cache = new LocatedProblems<>();
    private final AtomicInteger located = new AtomicInteger();

    private Optional<MapProblem> locate(String problem) {
        located.incrementAndGet();
        return problem.isEmpty() ? Optional.empty() : Optional.of(new MapProblem(new Bounds(0, 0, 1, 1), problem));
    }

    @Test
    void equalProblemsFromANewSnapshotGiveTheSameListWithoutLocatingThemAgain() {
        List<MapProblem> first = cache.of(new ArrayList<>(List.of("Cortocircuito")), 3, this::locate);

        List<MapProblem> second = cache.of(new ArrayList<>(List.of("Cortocircuito")), 3, this::locate);

        assertThat(second).isSameAs(first);
        assertThat(located).hasValue(1);
    }

    @Test
    void otherProblemsOrAnotherRevisionLocateThemAgain() {
        List<MapProblem> first = cache.of(List.of("Cortocircuito"), 3, this::locate);

        List<MapProblem> otherProblems = cache.of(List.of("Ancho distinto"), 3, this::locate);
        List<MapProblem> otherRevision = cache.of(List.of("Ancho distinto"), 4, this::locate);

        assertThat(otherProblems).isNotSameAs(first).extracting(MapProblem::text).containsExactly("Ancho distinto");
        assertThat(otherRevision).isNotSameAs(otherProblems);
    }

    @Test
    void problemsWithNoPlaceAreLeftOut() {
        assertThat(cache.of(List.of("", "Cortocircuito"), 1, this::locate)).extracting(MapProblem::text)
                .containsExactly("Cortocircuito");
    }
}
