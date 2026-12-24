package cl.almejo.vsim.core.computer.riscv;

/**
 * The interrupt requests at a clock edge, by level: the pins {@code EXT}, {@code TMR} and {@code SFT}. A pin that is
 * not a 0 or a 1 counts as 0: the part decides that and says so.
 *
 * @param external whether something outside asks for attention (EXT)
 * @param timer    whether the timer does (TMR)
 * @param software whether a program asked for it through a device (SFT)
 */
public record Rv32Inputs(boolean external, boolean timer, boolean software) {

    /** No request. */
    public static final Rv32Inputs NONE = new Rv32Inputs(false, false, false);
}
