package cl.almejo.vsim.core.simulation;

/** A problem of one Game Boy part, pointed at it: what the lists and the locating need without knowing which part. */
public sealed interface GameBoyPartProblem extends Problem permits GameBoyCoreProblem, GameBoyVideoProblem,
        GameBoySystemProblem, GameBoyCartridgeProblem, GameBoySoundProblem {

    /** The part. */
    String componentId();

    /** Whether the part goes on in spite of it. */
    boolean isWarning();
}
