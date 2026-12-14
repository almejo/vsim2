package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.value.Value;

import java.util.Objects;

/**
 * The state of one net at one instant, for «volver atrás» ({@link cl.almejo.vsim.core.simulation.history.EngineState}):
 * the value it carries and since when it is shorted ({@code conflictSince}, -1 when it is not). Kept by net id, so a
 * cosmetic edit that builds the engine's nets again still finds it.
 */
public record NetSnapshot(Value value, long conflictSince) {

    /** Rough bytes one snapshot holds (the record and its map entry; the {@link Value} is shared). */
    public static final long ESTIMATED_BYTES = 64;

    public NetSnapshot {
        Objects.requireNonNull(value, "value");
    }
}
