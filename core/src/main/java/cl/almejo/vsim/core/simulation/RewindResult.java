package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.Position;

import java.util.Objects;

/**
 * What one «retroceder» did (spec 2026-12-14-volver-atras-design §4.4): the engine went back from {@code from} to
 * {@code to}. {@code step} reports it as a step does: from the time it left to the time it reached, with the nets whose
 * value differs between the two positions (each with its aliases; a re-simulation would report every net it touched),
 * the next event pending and, for an edge rewind, the clock edge at the time it reached.
 */
public record RewindResult(Position from, Position to, StepResult step) {

    public RewindResult {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(step, "step");
    }
}
