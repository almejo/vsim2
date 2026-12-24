package cl.almejo.vsim.core.computer.w65c02;

/**
 * The control pins at the end of a cycle, as what they ask for: the pins themselves act at 0, here {@code true} means
 * «asked for».
 *
 * @param reset               RESB is 0: the processor starts again
 * @param hold                RDY is 0: this cycle is done again
 * @param interrupt           IRQB is 0: an interrupt is asked for as long as it stays so
 * @param nonMaskableInterrupt NMIB fell since the cycle before
 */
public record W65c02Inputs(boolean reset, boolean hold, boolean interrupt, boolean nonMaskableInterrupt) {

    /** Nothing asked for: every pin at 1. */
    public static final W65c02Inputs NONE = new W65c02Inputs(false, false, false, false);
}
