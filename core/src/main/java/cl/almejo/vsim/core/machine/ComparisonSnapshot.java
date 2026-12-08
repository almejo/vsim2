package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.SubcircuitTypes;

import java.util.Objects;

/**
 * What a «Comparar con» run reads of a circuit: a copy of its definitions and a registry over that copy
 * ({@link SubcircuitTypes#registryOver}). Taken with {@link #of} where the circuit may be read (the EDT for an open
 * one); a comparison then runs on any other thread over the copy, never over the live document.
 */
public record ComparisonSnapshot(ComponentTypeRegistry registry, CircuitDocument document) {

    public ComparisonSnapshot {
        Objects.requireNonNull(registry, "registry");
        Objects.requireNonNull(document, "document");
    }

    /** The definitions of {@code circuit} copied, with {@code registry}'s types over them. Reads {@code circuit}. */
    public static ComparisonSnapshot of(ComponentTypeRegistry registry, CircuitDocument circuit) {
        CircuitDocument copy = new CircuitDocument();
        circuit.definitions().forEach(copy::putDefinition);
        return new ComparisonSnapshot(SubcircuitTypes.registryOver(registry, copy), copy);
    }
}
