package cl.almejo.vsim.core.simulation;

/** A problem of one Game Boy part, pointed at it: what the lists and the locating need without knowing which part. */
public sealed interface GameBoyPartProblem extends Problem permits GameBoyCoreProblem, GameBoyVideoProblem,
        GameBoySystemProblem, GameBoyCartridgeProblem, GameBoySoundProblem {

    /** The part. */
    String componentId();

    /** Whether the part goes on in spite of it. */
    boolean isWarning();

    /** The block the problem comes from: the core, the video, the system, the cartridge or the sound. */
    GameBoyBlock block();

    /** What is wrong, one of the block's own causes. */
    Enum<?> cause();
}
