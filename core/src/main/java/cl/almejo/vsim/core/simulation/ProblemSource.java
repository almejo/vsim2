package cl.almejo.vsim.core.simulation;

import java.util.List;

/**
 * A behaviour whose warnings follow the simulation and not the wiring (the Game Boy parts): the engine lists them with
 * the circuit's other problems, and playback reads them again when the part changes what it shows.
 */
public interface ProblemSource {

    /** What is wrong with part {@code componentId} now; empty when nothing is. */
    List<? extends Problem> problems(String componentId);
}
