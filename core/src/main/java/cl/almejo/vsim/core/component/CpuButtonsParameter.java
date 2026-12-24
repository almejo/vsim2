package cl.almejo.vsim.core.component;

/**
 * The parameter every CPU part with the buttons |◀ ⏸ ▶ ▶| adds to its list: «Mostrar botones», under «Aspecto», on
 * by default. It changes only the drawing.
 */
public final class CpuButtonsParameter {

    /** The parameter's name, as saved in the circuit. */
    public static final String NAME = "show-buttons";

    /** The shared spec; a CPU part's type adds it to its parameters. */
    public static final ParameterSpec SHOW_BUTTONS =
            ParameterSpec.bool(NAME, true).asDisplayOnly().inGroup("appearance");

    private CpuButtonsParameter() {
    }
}
