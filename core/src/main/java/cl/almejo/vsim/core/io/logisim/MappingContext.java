package cl.almejo.vsim.core.io.logisim;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * What the mapper needs beyond the component: the circuit it is in (for the notes), VSim's registry (every part is
 * resolved by it), and what only the nets step knows: which way a splitter goes and which of the part's ends are wired
 * ({@code endConnected}, by the end's name; false for all until the nets step says).
 */
public record MappingContext(String circuit, ComponentTypeRegistry registry, SplitterDirection splitterDirection,
                             Predicate<String> endConnected) {

    public MappingContext {
        Objects.requireNonNull(circuit, "circuit");
        Objects.requireNonNull(registry, "registry");
        Objects.requireNonNull(splitterDirection, "splitterDirection");
        Objects.requireNonNull(endConnected, "endConnected");
    }

    /** A context for {@code circuit}: splitters split until the nets step says otherwise. */
    public static MappingContext of(String circuit, ComponentTypeRegistry registry) {
        return new MappingContext(circuit, registry, SplitterDirection.SPLIT, endName -> false);
    }

    public MappingContext withSplitterDirection(SplitterDirection direction) {
        return new MappingContext(circuit, registry, direction, endConnected);
    }

    /** This context where {@code connected} says whether the component's end of a given name is wired. */
    public MappingContext withEndConnected(Predicate<String> connected) {
        return new MappingContext(circuit, registry, splitterDirection, connected);
    }
}
