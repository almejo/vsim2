package cl.almejo.vsim.core.simulation;

/** A problem of one part of a computer, pointed at it: what the lists and the locating need whatever the part is. */
public sealed interface PartProblem extends Problem permits GameBoyPartProblem, Cpu6502Problem, RiscvCoreProblem {

    /** The part. */
    String componentId();

    /** Whether the part goes on in spite of it: a warning is only listed, an error counts on the red badge. */
    boolean isWarning();
}
